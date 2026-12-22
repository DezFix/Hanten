package hanten.wre.app.tracker.ui.updates

import android.content.Context
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import hanten.wre.app.R
import hanten.wre.app.core.model.MangaHistory
import hanten.wre.app.core.model.getLocalizedTitle
import hanten.wre.app.core.model.getPreferredBranch
import hanten.wre.app.core.parser.MangaDataRepository
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.prefs.ListMode
import hanten.wre.app.core.prefs.observeAsFlow
import hanten.wre.app.core.ui.model.DateTimeAgo
import hanten.wre.app.core.ui.util.ReversibleAction
import hanten.wre.app.core.ui.util.ReversibleHandle
import hanten.wre.app.core.ui.widgets.ChipsView
import hanten.wre.app.core.util.ext.calculateTimeAgo
import hanten.wre.app.core.util.ext.call
import hanten.wre.app.core.util.ext.getQuantityStringSafe
import hanten.wre.app.core.util.ext.onFirst
import hanten.wre.app.history.data.HistoryRepository
import hanten.wre.app.list.domain.ListFilterOption
import hanten.wre.app.list.domain.ListSortOrder
import hanten.wre.app.list.domain.MangaListMapper
import hanten.wre.app.list.domain.QuickFilterListener
import hanten.wre.app.list.ui.MangaListViewModel
import hanten.wre.app.list.ui.model.EmptyState
import hanten.wre.app.list.ui.model.ListHeader
import hanten.wre.app.list.ui.model.ListModel
import hanten.wre.app.list.ui.model.LoadingState
import hanten.wre.app.list.ui.model.MangaCompactListModel
import hanten.wre.app.list.ui.model.MangaDetailedListModel
import hanten.wre.app.list.ui.model.toErrorState
import hanten.wre.app.local.data.LocalStorageChanges
import hanten.wre.app.local.domain.model.LocalManga
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.parsers.model.MangaChapter
import hanten.wre.app.parsers.util.findById
import hanten.wre.app.tracker.domain.TrackingRepository
import hanten.wre.app.tracker.domain.UpdatesListQuickFilter
import hanten.wre.app.tracker.domain.model.MangaTracking
import hanten.wre.app.tracker.work.TrackWorker
import java.time.Instant
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

/**
 * «New chapters» (opened by «All» on Today): titles with unread new chapters, shown like the library —
 * compact, detailed or grid, with its own sort order and grouping by release day (⋮ → list options).
 */
@HiltViewModel
class UpdatesViewModel @Inject constructor(
	private val repository: TrackingRepository,
	private val settings: AppSettings,
	private val mangaListMapper: MangaListMapper,
	private val quickFilter: UpdatesListQuickFilter,
	private val historyRepository: HistoryRepository,
	private val mangaDataRepository: MangaDataRepository,
	private val scheduler: TrackWorker.Scheduler,
	@ApplicationContext private val context: Context,
	@LocalStorageChanges localStorageChanges: SharedFlow<LocalManga?>,
) : MangaListViewModel(settings, mangaDataRepository, localStorageChanges), QuickFilterListener by quickFilter {

	override val listMode = settings.observeAsFlow(AppSettings.KEY_LIST_MODE_UPDATED) { updatedListMode }
		.stateIn(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, settings.updatedListMode)

	val isRunning = scheduler.observeIsRunning()
		.stateIn(viewModelScope + Dispatchers.IO, SharingStarted.Lazily, false)

	private val tracks = quickFilter.appliedOptions.combineWithSettings().flatMapLatest { filterOptions ->
		repository.observeUpdatedManga(limit = 0, filterOptions = filterOptions)
	}

	/** Ready «chapters info» lines: the list is rebuilt on every change, reading all chapters each time is slow */
	private val chaptersInfoCache = ConcurrentHashMap<Long, Pair<ChaptersInfoKey, String>>()

	override val content = combine(
		tracks,
		quickFilter.appliedOptions,
		settings.observeAsFlow(AppSettings.KEY_UPDATED_GROUPING) { isUpdatedGroupingEnabled },
		settings.observeAsFlow(AppSettings.KEY_UPDATED_ORDER) { updatedSortOrder },
		observeListModeWithTriggers(),
	) { list, filters, grouping, order, mode ->
		when {
			list.isEmpty() -> listOfNotNull(
				quickFilter.filterItem(filters),
				EmptyState(
					icon = R.drawable.ic_empty_feed,
					textPrimary = R.string.new_chapters_empty_title,
					textSecondary = R.string.new_chapters_empty_text,
					actionStringRes = 0,
				),
			)

			else -> list.toUi(mode, filters, grouping, order)
		}
	}.onStart {
		loadingCounter.increment()
	}.onFirst {
		loadingCounter.decrement()
	}.catch {
		emit(listOf(it.toErrorState(canRetry = false)))
	}.stateIn(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, listOf(LoadingState))

	init {
		launchJob(Dispatchers.IO) {
			repository.gc()
		}
	}

	/** Pull down = look for new chapters in the library */
	override fun onRefresh() {
		scheduler.startNow()
	}

	override fun onRetry() = Unit

	/** Marks the selected titles read, with undo */
	fun markAsRead(ids: Set<Long>) {
		launchJob(Dispatchers.IO) {
			val counters = tracks.first().filter { it.manga.id in ids }.associate { it.manga.id to it.newChapters }
			clear(counters)
		}
	}

	fun markAllAsRead() {
		launchLoadingJob(Dispatchers.IO) {
			clear(tracks.first().associate { it.manga.id to it.newChapters })
		}
	}

	private suspend fun clear(counters: Map<Long, Int>) {
		if (counters.isEmpty()) return
		repository.clearUpdates(counters.keys)
		onActionDone.call(
			ReversibleAction(R.string.new_chapters_marked_read, ReversibleHandle { repository.restoreCounters(counters) }),
		)
	}

	private suspend fun List<MangaTracking>.toUi(
		mode: ListMode,
		filters: Set<ListFilterOption>,
		grouping: Boolean,
		order: ListSortOrder,
	): List<ListModel> {
		val histories = HashMap<Long, MangaHistory?>(size)
		for (item in this) {
			histories[item.manga.id] = historyRepository.getOne(item.manga)
		}
		fun historyOf(manga: Manga) = histories[manga.id]
		val sorted = when (order) {
			ListSortOrder.OLDEST -> sortedWith(compareBy(nullsLast<Instant>()) { it.lastChapterDate })
			ListSortOrder.NEW_CHAPTERS -> sortedByDescending { it.newChapters }
			ListSortOrder.ALPHABETIC -> sortedBy { it.manga.title.lowercase() }
			ListSortOrder.ALPHABETIC_REVERSE -> sortedByDescending { it.manga.title.lowercase() }
			ListSortOrder.LAST_READ -> sortedByDescending { historyOf(it.manga)?.updatedAt }
			ListSortOrder.LONG_AGO_READ -> sortedWith(compareBy(nullsLast<Instant>()) { historyOf(it.manga)?.updatedAt })
			ListSortOrder.PROGRESS -> sortedByDescending { historyOf(it.manga)?.percent ?: -1f }
			else -> this // newest release first, as the database returns it
		}
		val isGrouped = grouping && (order == ListSortOrder.UPDATED || order == ListSortOrder.OLDEST)
		val result = ArrayList<ListModel>(if (isGrouped) (size * 1.4).toInt() else size + 1)
		quickFilter.filterItem(filters)?.let(result::add)
		var prevHeader: DateTimeAgo? = null
		for (item in sorted) {
			if (isGrouped) {
				val header = item.lastChapterDate?.let { calculateTimeAgo(it) }
				if (header != prevHeader) {
					if (header != null) {
						result += ListHeader(header)
					}
					prevHeader = header
				}
			}
			result += when (val model = mangaListMapper.toListModel(item.manga, mode)) {
				is MangaCompactListModel -> model.copy(subtitle = chaptersInfo(item, historyOf(item.manga)))
				is MangaDetailedListModel -> model.copy(
					tags = listOf(ChipsView.ChipModel(title = chaptersInfo(item, historyOf(item.manga)))),
				)

				else -> model
			}
		}
		return result
	}

	/** «Глава 312–317 · 6 новых глав · Читаешь: Глава 310» from the stored chapter list */
	private suspend fun chaptersInfo(track: MangaTracking, history: MangaHistory?): String {
		val key = ChaptersInfoKey(track.lastChapterId, track.lastChapterDate, track.newChapters, history?.chapterId)
		chaptersInfoCache[track.manga.id]?.let { (cachedKey, info) ->
			if (cachedKey == key) return info
		}
		val res = context.resources
		val count = res.getQuantityStringSafe(R.plurals.new_chapters, track.newChapters, track.newChapters)
		val manga = mangaDataRepository.findMangaById(track.manga.id, withChapters = true) ?: return count
		val all = manga.chapters ?: return count
		val branch = all.findById(track.lastChapterId)?.branch ?: manga.getPreferredBranch(history)
		val chapters = manga.getChapters(branch).orEmpty()
		val newChapters = if (track.newChapters in 1..chapters.size) chapters.takeLast(track.newChapters) else emptyList()
		return buildString {
			chaptersRange(newChapters.firstOrNull(), newChapters.lastOrNull())?.let { append(it).append(" · ") }
			append(count)
			history?.let { all.findById(it.chapterId) }?.let {
				append(" · ").append(res.getString(R.string.new_chapters_stopped_at, shortTitle(it)))
			}
		}.also { chaptersInfoCache[track.manga.id] = key to it }
	}

	private fun chaptersRange(first: MangaChapter?, last: MangaChapter?): String? {
		if (last == null) return null
		val res = context.resources
		val lastNum = last.numberString()
		val firstNum = first?.numberString()
		return when {
			lastNum == null -> last.getLocalizedTitle(res)
			firstNum == null || firstNum == lastNum -> res.getString(R.string.chapter_number, lastNum)
			else -> res.getString(R.string.chapter_number, "$firstNum–$lastNum")
		}
	}

	private fun shortTitle(chapter: MangaChapter): String {
		val num = chapter.numberString()
		return if (num != null) {
			context.getString(R.string.chapter_number, num)
		} else {
			chapter.getLocalizedTitle(context.resources)
		}
	}

	private data class ChaptersInfoKey(
		val lastChapterId: Long,
		val lastChapterDate: Instant?,
		val newChapters: Int,
		val historyChapterId: Long?,
	)
}
