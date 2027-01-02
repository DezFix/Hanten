package hanten.wre.app.local.domain

import android.util.Log
import hanten.wre.app.core.model.LocalNovelSource
import hanten.wre.app.core.model.ids
import hanten.wre.app.core.model.isLocal
import hanten.wre.app.core.parser.MangaRepository
import hanten.wre.app.core.util.ext.printStackTraceDebug
import hanten.wre.app.favourites.domain.FavouritesRepository
import hanten.wre.app.history.data.HistoryRepository
import hanten.wre.app.local.data.LocalMangaRepository
import hanten.wre.app.local.domain.model.LocalManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.fold
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.parsers.model.MangaChapter
import hanten.wre.app.parsers.util.findById
import hanten.wre.app.parsers.util.recoverCatchingCancellable
import hanten.wre.app.parsers.util.runCatchingCancellable
import javax.inject.Inject

class DeleteReadChaptersUseCase @Inject constructor(
	private val localMangaRepository: LocalMangaRepository,
	private val historyRepository: HistoryRepository,
	private val mangaRepositoryFactory: MangaRepository.Factory,
	private val favouritesRepository: FavouritesRepository,
) {

	suspend operator fun invoke(manga: Manga, oldestOnly: Boolean = false, ignoreFavorite: Boolean = false): Int {
		if (manga.source == LocalNovelSource) {
			return 0 // a book is a single file: cutting chapters out would break it
		}
		if (!ignoreFavorite && favouritesRepository.isFavorite(manga.id)) {
			Log.d("DeleteReadChapters", "Skipping deletion for favorite manga: ${manga.title}")
			return 0
		}
		val localManga = if (manga.isLocal) {
			LocalManga(manga)
		} else {
			localMangaRepository.findSavedManga(manga) ?: run {
				Log.d("DeleteReadChapters", "Local manga not found for: ${manga.title}")
				return 0
			}
		}
		val task = getDeletionTask(localManga, oldestOnly) ?: run {
			Log.d("DeleteReadChapters", "No chapters to delete for: ${manga.title}")
			return 0
		}
		Log.d("DeleteReadChapters", "Deleting ${task.chaptersIds.size} chapters for: ${manga.title}")
		localMangaRepository.deleteChapters(task.manga.manga, task.chaptersIds)
		return task.chaptersIds.size
	}

	suspend operator fun invoke(): Int {
		val list = localMangaRepository.getList(0, null, null)
		if (list.isEmpty()) {
			return 0
		}
		return channelFlow {
			for (manga in list) {
				if (favouritesRepository.isFavorite(manga.id)) {
					continue
				}
				launch(Dispatchers.IO) {
					val task = runCatchingCancellable {
						getDeletionTask(LocalManga(manga))
					}.onFailure {
						it.printStackTraceDebug("DeleteReadChaptersUseCase::invoke")
					}.getOrNull()
					if (task != null) {
						send(task)
					}
				}
			}
		}.buffer().map {
			runCatchingCancellable {
				localMangaRepository.deleteChapters(it.manga.manga, it.chaptersIds)
				it.chaptersIds.size
			}.onFailure {
				it.printStackTraceDebug("DeleteReadChaptersUseCase::invoke")
			}.getOrDefault(0)
		}.fold(0) { acc, x -> acc + x }
	}

	private suspend fun getDeletionTask(manga: LocalManga, oldestOnly: Boolean = false): DeletionTask? {
		val history = historyRepository.getOne(manga.manga) ?: run {
			Log.d("DeleteReadChapters", "No history found for ${manga.manga.title}")
			return null
		}
		val allChapters = getAllChapters(manga).sortedWith(compareBy({ it.volume }, { it.number })) // Ensure oldest first
		if (allChapters.isEmpty()) {
			Log.d("DeleteReadChapters", "No chapters list found for ${manga.manga.title}")
			return null
		}
		val historyChapter = allChapters.findById(history.chapterId) ?: run {
			Log.d("DeleteReadChapters", "History chapter ${history.chapterId} not found in all chapters for ${manga.manga.title}")
			return null
		}
		val branch = historyChapter.branch
		val readChapters = allChapters.filter { x -> x.branch == branch }.takeWhile { it.id != history.chapterId }
		
		if (readChapters.isEmpty()) {
			Log.d("DeleteReadChapters", "No read chapters before ${history.chapterId} (number: ${historyChapter.number}) in branch $branch for ${manga.manga.title}")
			return null
		}

		// Only consider chapters that are actually downloaded
		val downloadedChapters = localMangaRepository.getDetails(manga.manga).chapters.orEmpty()
		val downloadedIds = downloadedChapters.ids()
		
		val toDelete = readChapters.filter { it.id in downloadedIds }
		
		if (toDelete.isEmpty()) {
			Log.d("DeleteReadChapters", "All ${readChapters.size} read chapters in branch $branch are already deleted for ${manga.manga.title}")
			return null
		}

		Log.d("DeleteReadChapters", "Found ${toDelete.size} read and downloaded chapters for ${manga.manga.title}. oldestOnly=$oldestOnly. oldest chapter number: ${toDelete.first().number}")
		
		return DeletionTask(
			manga = manga,
			chaptersIds = if (oldestOnly) setOf(toDelete.first().id) else toDelete.ids(),
		)
	}

	private suspend fun getAllChapters(manga: LocalManga): List<MangaChapter> = runCatchingCancellable {
		val remoteManga = checkNotNull(localMangaRepository.getRemoteManga(manga.manga))
		checkNotNull(mangaRepositoryFactory.create(remoteManga.source).getDetails(remoteManga).chapters)
	}.recoverCatchingCancellable {
		checkNotNull(
			manga.manga.chapters.let {
				if (it.isNullOrEmpty()) {
					localMangaRepository.getDetails(manga.manga).chapters
				} else {
					it
				}
			},
		)
	}.getOrDefault(manga.manga.chapters.orEmpty())

	private class DeletionTask(
		val manga: LocalManga,
		val chaptersIds: Set<Long>,
	)
}
