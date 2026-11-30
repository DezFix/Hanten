package hanten.wre.app.tracker.ui.updates

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import hanten.wre.app.core.prefs.ListMode
import hanten.wre.app.core.prefs.observeAsStateFlow
import hanten.wre.app.list.domain.MangaListMapper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import hanten.wre.app.R
import hanten.wre.app.core.model.getPreferredBranch
import hanten.wre.app.core.parser.MangaDataRepository
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.prefs.observeAsFlow
import hanten.wre.app.core.ui.BaseViewModel
import hanten.wre.app.core.ui.model.DateTimeAgo
import hanten.wre.app.core.ui.util.ReversibleAction
import hanten.wre.app.core.ui.util.ReversibleHandle
import hanten.wre.app.core.util.ext.MutableEventFlow
import hanten.wre.app.core.util.ext.calculateTimeAgo
import hanten.wre.app.core.util.ext.call
import hanten.wre.app.history.data.HistoryRepository
import hanten.wre.app.list.domain.ListFilterOption
import hanten.wre.app.list.ui.model.EmptyState
import hanten.wre.app.list.ui.model.ListHeader
import hanten.wre.app.list.ui.model.ListModel
import hanten.wre.app.list.ui.model.LoadingState
import hanten.wre.app.list.ui.model.toErrorState
import hanten.wre.app.parsers.util.findById
import hanten.wre.app.reader.ui.ReaderState
import hanten.wre.app.tracker.domain.TrackingRepository
import hanten.wre.app.tracker.domain.model.MangaTracking
import hanten.wre.app.tracker.work.TrackWorker
import javax.inject.Inject

/**
 * «New chapters» opened by «All» on Today: one plain list of titles with unread new chapters,
 * newest release first, grouped by day. The old check log lives in the menu as «Check history».
 */
@HiltViewModel
class NewChaptersViewModel @Inject constructor(
	private val repository: TrackingRepository,
	private val historyRepository: HistoryRepository,
	private val mangaDataRepository: MangaDataRepository,
	private val scheduler: TrackWorker.Scheduler,
	private val mangaListMapper: MangaListMapper,
	private val settings: AppSettings,
) : BaseViewModel() {

	val isRunning = scheduler.observeIsRunning()
		.stateIn(viewModelScope + Dispatchers.IO, SharingStarted.Lazily, false)

	val onActionDone = MutableEventFlow<ReversibleAction>()

	private val tracks = settings.observeAsFlow(AppSettings.KEY_DISABLE_NSFW) { isNsfwContentDisabled }
		.flatMapLatest { skipNsfw ->
			repository.observeUpdatedManga(0, if (skipNsfw) setOf(ListFilterOption.SFW) else emptySet())
		}

	/** Rows with chapter details or a cover grid, picked in ⋮ → «Вид» */
	val isGrid = settings.observeAsStateFlow(
		scope = viewModelScope + Dispatchers.IO,
		key = AppSettings.KEY_NEW_CHAPTERS_GRID,
		valueProducer = { isNewChaptersGrid },
	)

	val content = combine(tracks, isGrid) { list, grid ->
		if (list.isEmpty()) {
			listOf(
				EmptyState(
					icon = R.drawable.ic_empty_feed,
					textPrimary = R.string.new_chapters_empty_title,
					textSecondary = R.string.new_chapters_empty_text,
					actionStringRes = R.string.check_new_chapters,
				),
			)
		} else {
			list.toUi(grid)
		}
	}.catch { e ->
		emit(listOf(e.toErrorState(canRetry = false)))
	}.stateIn(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, listOf(LoadingState))

	fun update() {
		scheduler.startNow()
	}

	fun markAsRead(item: NewChaptersItem) {
		launchJob(Dispatchers.IO) {
			val counters = mapOf(item.manga.id to item.count)
			repository.clearUpdates(counters.keys)
			onActionDone.call(ReversibleAction(R.string.new_chapters_marked_read, undoHandle(counters)))
		}
	}

	fun markAllAsRead() {
		launchLoadingJob(Dispatchers.IO) {
			val counters = tracks.first().associate { it.manga.id to it.newChapters }
			if (counters.isEmpty()) return@launchLoadingJob
			repository.clearUpdates(counters.keys)
			onActionDone.call(ReversibleAction(R.string.new_chapters_marked_read, undoHandle(counters)))
		}
	}

	private fun undoHandle(counters: Map<Long, Int>) = ReversibleHandle {
		repository.restoreCounters(counters)
	}

	fun setGrid(isGrid: Boolean) {
		settings.isNewChaptersGrid = isGrid
	}

	private suspend fun List<MangaTracking>.toUi(grid: Boolean): List<ListModel> {
		val result = ArrayList<ListModel>((size * 1.3).toInt() + 1)
		var prevHeader: DateTimeAgo? = null
		var hasUnknownHeader = false
		for (track in this) {
			val header = track.lastChapterDate?.let { calculateTimeAgo(it) }
			if (header != null) {
				if (header != prevHeader) {
					result += ListHeader(header)
					prevHeader = header
				}
			} else if (!hasUnknownHeader) {
				result += ListHeader(R.string.new_chapters_date_unknown)
				hasUnknownHeader = true
				prevHeader = null
			}
			// the grid card shows the new chapters count as its badge, like the library
			result += if (grid) mangaListMapper.toListModel(track.manga, ListMode.GRID) else toItem(track)
		}
		return result
	}

	private suspend fun toItem(track: MangaTracking): NewChaptersItem {
		val manga = mangaDataRepository.findMangaById(track.manga.id, withChapters = true) ?: track.manga
		val history = historyRepository.getOne(manga)
		val allChapters = manga.chapters
		val branch = allChapters?.findById(track.lastChapterId)?.branch ?: manga.getPreferredBranch(history)
		val chapters = manga.getChapters(branch).orEmpty()
		val count = track.newChapters
		val newChapters = if (count in 1..chapters.size) chapters.takeLast(count) else emptyList()
		val stoppedAt = history?.let { allChapters?.findById(it.chapterId) }
		val firstNewIndex = chapters.size - newChapters.size
		val stoppedIndex = if (stoppedAt != null) chapters.indexOf(stoppedAt) else -1
		// The chapter right before the new ones is finished: go straight to the first new chapter
		val readState = newChapters.firstOrNull()?.takeIf {
			stoppedIndex == firstNewIndex - 1 && history != null && history.percent >= FINISHED_PERCENT
		}?.let { ReaderState(chapterId = it.id, page = 0, scroll = 0) }
		return NewChaptersItem(
			manga = manga,
			override = mangaDataRepository.getOverride(manga.id),
			count = count,
			firstNew = newChapters.firstOrNull(),
			lastNew = newChapters.lastOrNull(),
			stoppedAt = stoppedAt,
			isStarted = history != null,
			branch = branch,
			readState = readState,
		)
	}

	private companion object {

		const val FINISHED_PERCENT = 0.9f
	}
}
