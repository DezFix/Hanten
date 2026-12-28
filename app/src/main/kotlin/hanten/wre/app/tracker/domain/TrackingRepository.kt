package hanten.wre.app.tracker.domain

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.withTransaction
import dagger.Reusable
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onStart
import hanten.wre.app.core.db.MangaDatabase
import hanten.wre.app.core.db.entity.toManga
import hanten.wre.app.core.db.entity.toMangaTags
import hanten.wre.app.core.parser.MangaRepository
import hanten.wre.app.core.parser.ParserMangaRepository
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.util.ext.mapItems
import hanten.wre.app.core.util.ext.toInstantOrNull
import hanten.wre.app.details.domain.ProgressUpdateUseCase
import hanten.wre.app.list.domain.ListFilterOption
import hanten.wre.app.parsers.config.ConfigKey
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.parsers.model.MangaState
import hanten.wre.app.parsers.util.ifZero
import hanten.wre.app.tracker.data.TrackEntity
import hanten.wre.app.tracker.data.TrackLogEntity
import hanten.wre.app.tracker.data.toTrackingLogItem
import hanten.wre.app.tracker.domain.model.MangaTracking
import hanten.wre.app.tracker.domain.model.MangaUpdates
import hanten.wre.app.tracker.domain.model.TrackingLogItem
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

private const val NO_ID = 0L
private const val MAX_LOG_SIZE = 120

@Reusable
class TrackingRepository @Inject constructor(
	private val db: MangaDatabase,
	private val settings: AppSettings,
	private val progressUpdateUseCase: ProgressUpdateUseCase,
	@ApplicationContext private val context: Context,
	private val mangaRepositoryFactory: MangaRepository.Factory,
) {

	private var isGcCalled = AtomicBoolean(false)

	suspend fun getNewChaptersCount(mangaId: Long): Int {
		return db.getTracksDao().findNewChapters(mangaId)
	}

	fun observeNewChaptersCount(mangaId: Long): Flow<Int> {
		return db.getTracksDao().observeNewChapters(mangaId)
			.distinctUntilChanged()
	}

	@Deprecated("")
	fun observeUpdatedMangaCount(): Flow<Int> {
		return db.getTracksDao().observeUpdateMangaCount()
			.distinctUntilChanged()
			.onStart { gcIfNotCalled() }
	}

	fun observeUnreadUpdatesCount(): Flow<Int> {
		return db.getTrackLogsDao().observeUnreadCount()
			.distinctUntilChanged()
	}

	fun observeUpdatedManga(limit: Int, filterOptions: Set<ListFilterOption>): Flow<List<MangaTracking>> {
		return db.getTracksDao().observeUpdatedManga(limit, filterOptions)
			.mapItems {
				MangaTracking(
					manga = it.manga.toManga(it.tags.toMangaTags(), null),
					lastChapterId = it.track.lastChapterId,
					lastCheck = it.track.lastCheckTime.toInstantOrNull(),
					lastChapterDate = it.track.lastChapterDate.toInstantOrNull(),
					newChapters = it.track.newChapters,
				)
			}.distinctUntilChanged()
			.onStart { gcIfNotCalled() }
	}

	suspend fun getTracks(offset: Int, limit: Int): List<MangaTracking> {
		val skipFinished = settings.isTrackSkipFinished
		val skipWithNew = settings.isTrackSkipWithNew
		val startedIds = if (settings.isTrackSkipNotStarted) db.getHistoryDao().findAllIds().toHashSet() else null
		// The limit must be applied after the filter: skipped titles keep their old check time, stay at the
		// head of the queue forever and would take up the whole batch, so nothing would ever be checked
		return db.getTracksDao().findAll(offset = 0, limit = Int.MAX_VALUE)
			.asSequence()
			.filter { track ->
				val manga = track.manga.toManga(emptySet(), null)
				!isUpdateCheckingDisabled(manga) && !isSkippedBySmartUpdates(manga, track.track, skipFinished, skipWithNew, startedIds)
			}
			.drop(offset)
			.take(limit)
			.map {
				MangaTracking(
					manga = it.manga.toManga(emptySet(), null),
					lastChapterId = it.track.lastChapterId,
					lastCheck = it.track.lastCheckTime.toInstantOrNull(),
					lastChapterDate = it.track.lastChapterDate.toInstantOrNull(),
					newChapters = it.track.newChapters,
				)
			}
			.toList()
	}

	/** Smart updates: finished titles get no chapters; unread new ones and not started titles can wait */
	private fun isSkippedBySmartUpdates(
		manga: Manga,
		track: TrackEntity,
		skipFinished: Boolean,
		skipWithNew: Boolean,
		startedIds: Set<Long>?,
	): Boolean = when {
		skipFinished && (manga.state == MangaState.FINISHED || manga.state == MangaState.ABANDONED) -> true
		skipWithNew && track.newChapters > 0 -> true
		startedIds != null && manga.id !in startedIds -> true
		else -> false
	}

	private fun isUpdateCheckingDisabled(manga: Manga): Boolean {
		val repository = mangaRepositoryFactory.create(manga.source)
		if (repository !is ParserMangaRepository) {
			return false
		}
		val configKeys = repository.getConfigKeys()
		val disableKey = configKeys.filterIsInstance<ConfigKey.DisableUpdateChecking>().firstOrNull()
		return disableKey?.defaultValue == true
	}

	@Deprecated("")
	suspend fun getTrack(manga: Manga): MangaTracking {
		return getTrackOrNull(manga) ?: MangaTracking(
			manga = manga,
			lastChapterId = NO_ID,
			lastCheck = null,
			lastChapterDate = null,
			newChapters = 0,
		)
	}

	suspend fun getTrackOrNull(manga: Manga): MangaTracking? {
		val track = db.getTracksDao().find(manga.id) ?: return null
		return MangaTracking(
			manga = manga,
			lastChapterId = track.lastChapterId,
			lastCheck = track.lastCheckTime.toInstantOrNull(),
			lastChapterDate = track.lastChapterDate.toInstantOrNull(),
			newChapters = track.newChapters,
		)
	}

	@VisibleForTesting
	suspend fun deleteTrack(mangaId: Long) {
		db.getTracksDao().delete(mangaId)
	}

	fun observeTrackingLog(limit: Int, filterOptions: Set<ListFilterOption>): Flow<List<TrackingLogItem>> {
		return db.getTrackLogsDao().observeAll(limit, filterOptions)
			.mapItems { it.toTrackingLogItem() }
			.distinctUntilChanged()
			.onStart { gcIfNotCalled() }
	}

	suspend fun getLogsCount() = db.getTrackLogsDao().count()

	suspend fun clearLogs() = db.getTrackLogsDao().clear()

	suspend fun clearCounters() = db.getTracksDao().clearCounters()

	suspend fun markAsRead(trackLogId: Long) = db.getTrackLogsDao().markAsRead(trackLogId)

	suspend fun gc() = db.withTransaction {
		db.getTracksDao().gc()
		db.getTrackLogsDao().run {
			gc()
			trim(MAX_LOG_SIZE)
		}
	}

	suspend fun saveUpdates(updates: MangaUpdates) {
		val isNewChapters = updates is MangaUpdates.Success && updates.isValid && updates.newChapters.isNotEmpty()
		db.withTransaction {
			val track = getOrCreateTrack(updates.manga.id).mergeWith(updates)
			db.getTracksDao().upsert(track)
			if (isNewChapters) {
				val now = System.currentTimeMillis()
				// The feed is sorted and grouped by this time: use the release date of the newest chapter,
				// not the moment the worker happened to check this manga
				val releasedAt = updates.newChapters.maxOf { it.uploadDate }
				val logEntity = TrackLogEntity(
					mangaId = updates.manga.id,
					chapters = updates.newChapters.joinToString("\n") { x -> x.name },
					createdAt = if (releasedAt in 1..now) releasedAt else now,
					isUnread = true,
				)
				db.getTrackLogsDao().insert(logEntity)
			}
		}
		// Network I/O must stay outside the transaction, otherwise a parser failure rolls back the
		// track upsert and the update log, and the write lock is held for the whole request
		if (isNewChapters) {
			progressUpdateUseCase(updates.manga)
		}
	}

	/** When the library was last checked for new chapters (null if never) */
	fun observeLastCheckTime(): Flow<Long?> = db.getTracksDao().observeLastCheckTime()
		.distinctUntilChanged()

	/** Puts the new chapters counters back (undo of «mark as read») */
	suspend fun restoreCounters(counters: Map<Long, Int>) = db.withTransaction {
		for ((mangaId, count) in counters) {
			db.getTracksDao().setCounter(mangaId, count)
		}
	}

	suspend fun clearUpdates(ids: Collection<Long>) {
		when {
			ids.isEmpty() -> return
			ids.size == 1 -> db.getTracksDao().clearCounter(ids.single())
			else -> db.withTransaction {
				for (id in ids) {
					db.getTracksDao().clearCounter(id)
				}
			}
		}
	}

	suspend fun mergeWith(tracking: MangaTracking) {
		val entity = TrackEntity(
			mangaId = tracking.manga.id,
			lastChapterId = tracking.lastChapterId,
			newChapters = tracking.newChapters,
			lastCheckTime = tracking.lastCheck?.toEpochMilli() ?: 0L,
			lastChapterDate = tracking.lastChapterDate?.toEpochMilli() ?: 0L,
			lastResult = TrackEntity.RESULT_EXTERNAL_MODIFICATION,
			lastError = null,
		)
		db.getTracksDao().upsert(entity)
	}

	suspend fun getCategoriesCount(): IntArray {
		val categories = db.getFavouriteCategoriesDao().findAll()
		return intArrayOf(
			categories.count { it.track },
			categories.size,
		)
	}

	suspend fun updateTracks() = db.withTransaction {
		val dao = db.getTracksDao()
		dao.gc()
		val ids = dao.findAllIds().toMutableSet()
		val size = ids.size
		// history
		if (AppSettings.TRACK_HISTORY in settings.trackSources) {
			val historyIds = db.getHistoryDao().findAllIds()
			for (mangaId in historyIds) {
				if (!ids.remove(mangaId)) {
					dao.upsert(TrackEntity.create(mangaId))
				}
			}
		}
		// favorites
		if (AppSettings.TRACK_FAVOURITES in settings.trackSources) {
			val favoritesIds = db.getFavouritesDao().findIdsWithTrack()
			for (mangaId in favoritesIds) {
				if (!ids.remove(mangaId)) {
					dao.upsert(TrackEntity.create(mangaId))
				}
			}
		}
		// remove unused
		for (mangaId in ids) {
			dao.delete(mangaId)
		}
		size - ids.size
	}

	private suspend fun getOrCreateTrack(mangaId: Long): TrackEntity {
		return db.getTracksDao().find(mangaId) ?: TrackEntity.create(mangaId)
	}

	private fun TrackEntity.mergeWith(updates: MangaUpdates): TrackEntity {
		return when (updates) {
			is MangaUpdates.Failure -> TrackEntity(
				mangaId = mangaId,
				lastChapterId = lastChapterId,
				newChapters = newChapters,
				lastCheckTime = System.currentTimeMillis(),
				lastChapterDate = lastChapterDate,
				lastResult = TrackEntity.RESULT_FAILED,
				lastError = updates.error?.toString(),
			)

			is MangaUpdates.Success -> TrackEntity(
				mangaId = mangaId,
				lastChapterId = updates.manga.getChapters(updates.branch).lastOrNull()?.id ?: NO_ID,
				newChapters = if (updates.isValid) newChapters + updates.newChapters.size else 0,
				lastCheckTime = System.currentTimeMillis(),
				lastChapterDate = updates.lastChapterDate().ifZero { lastChapterDate },
				lastResult = if (updates.isNotEmpty()) TrackEntity.RESULT_HAS_UPDATE else TrackEntity.RESULT_NO_UPDATE,
				lastError = null,
			)
		}
	}

	private suspend fun gcIfNotCalled() {
		if (isGcCalled.compareAndSet(false, true)) {
			gc()
		}
	}
}
