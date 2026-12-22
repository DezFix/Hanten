package hanten.wre.app.novel.data.offline

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.PendingIntentCompat
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.Reusable
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import hanten.wre.app.core.model.toReaderHtml
import hanten.wre.app.R
import hanten.wre.app.core.parser.MangaDataRepository
import hanten.wre.app.core.parser.MangaRepository
import hanten.wre.app.download.data.repository.DownloadQueueRepository
import hanten.wre.app.download.domain.mergeChaptersIds
import hanten.wre.app.core.util.ext.awaitUniqueWorkInfoByName
import hanten.wre.app.core.util.ext.awaitWorkInfosByTag
import hanten.wre.app.core.util.ext.getWorkInputData
import hanten.wre.app.core.util.ext.toFileNameSafe
import hanten.wre.app.core.util.ext.trySetForeground
import hanten.wre.app.local.data.LocalMangaRepository
import hanten.wre.app.core.util.ext.printStackTraceDebug
import hanten.wre.app.download.ui.worker.DownloadSchedulerWorker
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.parsers.util.runCatchingCancellable
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltWorker
class NovelDownloadWorker @AssistedInject constructor(
	@Assisted context: Context,
	@Assisted params: WorkerParameters,
	private val mangaDataRepository: MangaDataRepository,
	private val repositoryFactory: MangaRepository.Factory,
	private val offlineRepository: NovelOfflineRepository,
	private val epubExporter: NovelEpubExporter,
	private val localMangaRepository: LocalMangaRepository,
	private val downloadQueueRepository: DownloadQueueRepository,
) : CoroutineWorker(context, params) {

	override suspend fun doWork(): Result {
		// Android 12+ may forbid this for a work started in background: keep downloading as a regular work
		trySetForeground()
		val mangaId = inputData.getLong(KEY_MANGA_ID, 0L)
		return try {
			val chapterIds = inputData.getLongArray(KEY_CHAPTER_IDS)?.toList().orEmpty()
			val manga = mangaDataRepository.findMangaById(mangaId, withChapters = true)
				?: return Result.failure()
			val chapters = chapterIds.mapNotNull { chapterId ->
				manga.chapters?.firstOrNull { it.id == chapterId }
			}
			val repository = repositoryFactory.create(manga.source)
			val total = chapters.size
			var done = 0
			var failed = 0
			setProgress(progressData(manga, done, total))
			for (chapter in chapters) {
				if (isStopped) {
					return Result.failure()
				}
				coroutineContext.ensureActive()
				if (!offlineRepository.isChapterDownloaded(manga.id, chapter.id)) {
					try {
						val html = repository.getChapterContent(chapter).toReaderHtml()
						if (html.isBlank()) {
							failed++
						} else {
							offlineRepository.cacheChapter(manga, chapter, html, explicit = true)
						}
					} catch (e: CancellationException) {
						throw e
					} catch (e: IOException) {
						throw e // network problem: retry the whole work later
					} catch (e: Exception) {
						// One broken chapter (parse error, removed page) must not stop the rest.
						e.printStackTraceDebug("NovelDownloadWorker::chapter ${chapter.id}")
						failed++
					}
				}
				done++
				setProgress(progressData(manga, done, total))
			}
			if (total > 0 && failed == total) {
				return failAndPause(mangaId)
			}
			exportEpub(manga)
			downloadQueueRepository.removeCompleted(manga.id, chapterIds.toLongArray())
			Result.success()
		} catch (e: CancellationException) {
			throw e
		} catch (e: IOException) {
			if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else failAndPause(mangaId)
		} catch (e: Throwable) {
			e.printStackTraceDebug("NovelDownloadWorker::doWork")
			failAndPause(mangaId)
		} finally {
			NotificationManagerCompat.from(applicationContext).cancel(id.hashCode())
			// Let the queue move on right away instead of the scheduler polling for us
			DownloadSchedulerWorker.enqueue(WorkManager.getInstance(applicationContext), delay = 1000)
		}
	}

	/**
	 * A failed novel keeps its queue row (to be retried by the user), but paused: otherwise the scheduler
	 * starts the same failing download again and again, keeping the phone awake.
	 */
	private suspend fun failAndPause(mangaId: Long): Result {
		runCatchingCancellable {
			downloadQueueRepository.getQueue()
				.filter { it.mangaId == mangaId }
				.forEach { downloadQueueRepository.updatePaused(it.id, true) }
		}.onFailure {
			it.printStackTraceDebug("NovelDownloadWorker::failAndPause")
		}
		return Result.failure()
	}

	override suspend fun getForegroundInfo(): ForegroundInfo {
		val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
			.setName(applicationContext.getString(R.string.downloads))
			.setShowBadge(false)
			.setSound(null, null)
			.setVibrationEnabled(false)
			.build()
		NotificationManagerCompat.from(applicationContext).createNotificationChannel(channel)
		val contentIntent = PendingIntentCompat.getActivity(
			applicationContext,
			0,
			Intent(applicationContext, hanten.wre.app.download.ui.list.DownloadsActivity::class.java).apply {
				flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
			},
			0,
			false,
		)
		val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
			.setSmallIcon(R.drawable.ic_download)
			.setContentTitle(applicationContext.getString(R.string.downloads))
			.setContentText(applicationContext.getString(R.string.novel_download_started))
			.setContentIntent(contentIntent)
			.setOngoing(true)
			.setPriority(NotificationCompat.PRIORITY_LOW)
			.setCategory(NotificationCompat.CATEGORY_PROGRESS)
			.build()
		return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
			ForegroundInfo(id.hashCode(), notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
		} else {
			ForegroundInfo(id.hashCode(), notification)
		}
	}

	private suspend fun exportEpub(manga: Manga) {
		val root = localMangaRepository.getOutputDir(manga, fallback = null) ?: return
		if (!root.exists() && !root.mkdirs()) return
		epubExporter.export(manga.id, File(root, "${manga.title.toFileNameSafe()}.epub"))
	}

	private fun progressData(manga: Manga, done: Int, total: Int) = workDataOf(
		KEY_MANGA_ID to manga.id,
		KEY_PROGRESS to done,
		KEY_MAX to total,
		KEY_TITLE to manga.title,
	)

	private fun Manga.originUrl(): String? = runCatchingCancellable {
		val uri = URI(publicUrl.ifBlank { url })
		val host = uri.host ?: return@runCatchingCancellable null
		"${uri.scheme ?: "https"}://$host/"
	}.getOrNull()

	companion object {

		const val TAG = "novel_download"
		const val TAG_MANGA_PREFIX = "novel_manga_"
		private const val CHANNEL_ID = "novel_downloads"
		const val KEY_MANGA_ID = "manga_id"
		const val KEY_CHAPTER_IDS = "chapter_ids"
		const val KEY_ALLOW_METERED = "allow_metered"
		const val KEY_PROGRESS = "progress"
		const val KEY_MAX = "max"
		const val KEY_TITLE = "title"
		private const val MAX_ATTEMPTS = 5

		fun uniqueName(mangaId: Long) = "novel_download_$mangaId"

		fun createRequest(
			manga: Manga,
			chapterIds: LongArray,
			allowMetered: Boolean,
		): OneTimeWorkRequest = OneTimeWorkRequestBuilder<NovelDownloadWorker>()
			.setConstraints(
				Constraints.Builder()
					.setRequiredNetworkType(
						if (allowMetered) NetworkType.CONNECTED else NetworkType.UNMETERED,
					)
					.build(),
			)
			.addTag(TAG)
			.addTag(TAG_MANGA_PREFIX + manga.id)
			.setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
			.setInputData(
				workDataOf(
					KEY_MANGA_ID to manga.id,
					KEY_CHAPTER_IDS to chapterIds,
					KEY_ALLOW_METERED to allowMetered,
				),
			)
			.build()
	}
}

@Reusable
class NovelDownloadScheduler @Inject constructor(
	@ApplicationContext context: Context,
	private val workManager: WorkManager,
	private val mangaDataRepository: MangaDataRepository,
	private val downloadQueueRepository: DownloadQueueRepository,
) {

	suspend fun enqueue(manga: Manga, chapterIds: LongArray, allowMetered: Boolean) {
		mangaDataRepository.storeManga(manga, replaceExisting = true)
		workManager.enqueueUniqueWork(
			NovelDownloadWorker.uniqueName(manga.id),
			// KEEP silently dropped chapters selected while another download of the
			// same novel was running. Append them as the next work instead.
			ExistingWorkPolicy.APPEND_OR_REPLACE,
			NovelDownloadWorker.createRequest(manga, chapterIds, allowMetered),
		)
	}

	/** Stops the running work and puts the chapters it was downloading back into the queue as paused. */
	suspend fun pause(manga: Manga) {
		val uniqueName = NovelDownloadWorker.uniqueName(manga.id)
		val inputs = workManager.awaitUniqueWorkInfoByName(uniqueName)
			.filterNot { it.state.isFinished }
			.mapNotNull { workManager.getWorkInputData(it.id) }
		downloadQueueRepository.getQueue()
			.filter { it.mangaId == manga.id }
			.forEach { downloadQueueRepository.updatePaused(it.id, true) }
		// Chapters that are already in the queue are skipped there
		downloadQueueRepository.addToQueue(
			manga = manga,
			chaptersIds = mergeChaptersIds(inputs.map { it.getLongArray(NovelDownloadWorker.KEY_CHAPTER_IDS) }),
			wifiOnly = inputs.none { it.getBoolean(NovelDownloadWorker.KEY_ALLOW_METERED, false) },
			isPaused = true,
		)
		workManager.cancelUniqueWork(uniqueName)
	}

	fun observeWorks(): Flow<List<WorkInfo>> = workManager.getWorkInfosByTagFlow(NovelDownloadWorker.TAG)

	/** The queue row goes first, otherwise the scheduler would start the cancelled download again. */
	suspend fun cancel(mangaId: Long) {
		downloadQueueRepository.removeFromQueueByManga(mangaId)
		workManager.cancelUniqueWork(NovelDownloadWorker.uniqueName(mangaId))
	}

	/** Cancels all novels being downloaded; titles still waiting in the queue stay there. */
	suspend fun cancelAll() {
		workManager.awaitWorkInfosByTag(NovelDownloadWorker.TAG)
			.filterNot { it.state.isFinished }
			.flatMap { it.tags }
			.filter { it.startsWith(NovelDownloadWorker.TAG_MANGA_PREFIX) }
			.mapNotNull { it.removePrefix(NovelDownloadWorker.TAG_MANGA_PREFIX).toLongOrNull() }
			.distinct()
			.forEach { downloadQueueRepository.removeFromQueueByManga(it) }
		workManager.cancelAllWorkByTag(NovelDownloadWorker.TAG)
	}
}
