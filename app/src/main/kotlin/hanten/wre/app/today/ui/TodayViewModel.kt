package hanten.wre.app.today.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import hanten.wre.app.core.prefs.observeAsFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.plus
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.prefs.ListMode
import hanten.wre.app.core.ui.BaseViewModel
import hanten.wre.app.history.data.HistoryRepository
import hanten.wre.app.history.domain.model.MangaWithHistory
import hanten.wre.app.list.domain.ListSortOrder
import hanten.wre.app.list.domain.MangaListMapper
import hanten.wre.app.list.ui.model.MangaListModel
import hanten.wre.app.tracker.domain.TrackingRepository
import hanten.wre.app.tracker.work.TrackWorker
import hanten.wre.app.upcoming.domain.GetUpcomingUseCase
import hanten.wre.app.upcoming.domain.UpcomingItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * "Today" home: what to continue, what got new chapters, what was read recently.
 * Covers use the same grid cards as the library, so type labels, icons and progress look the same everywhere.
 */
@HiltViewModel
class TodayViewModel @Inject constructor(
	historyRepository: HistoryRepository,
	trackingRepository: TrackingRepository,
	settings: AppSettings,
	private val mangaListMapper: MangaListMapper,
	private val trackScheduler: TrackWorker.Scheduler,
	private val getUpcoming: GetUpcomingUseCase,
) : BaseViewModel() {

	val isTrackerEnabled = settings.isTrackerEnabled

	val isCheckingUpdates = trackScheduler.observeIsRunning()
		.stateIn(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, false)

	fun checkNewChapters() {
		trackScheduler.startNow()
	}

	/** Null while loading; the first item is the "Continue" card. */
	val history = historyRepository.observeAllWithHistory(ListSortOrder.LAST_READ, emptySet(), HISTORY_LIMIT)
		.withErrorHandling()
		.stateIn<List<MangaWithHistory>?>(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, null)

	/** Everything read recently except the "Continue" title: manga and ranobe together. */
	val recent = history.filterNotNull()
		.map { list -> mangaListMapper.toListModelList(list.drop(1).map { it.manga }, ListMode.GRID) }
		.stateIn<List<MangaListModel>>(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, emptyList())

	/** Last time the library was checked for new chapters, for the «nothing new» line */
	val lastCheckTime = if (settings.isTrackerEnabled) {
		trackingRepository.observeLastCheckTime()
	} else {
		flowOf(null)
	}.stateIn<Long?>(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, null)

	/**
	 * Really new chapters only: unread ones released in the last [AppSettings.todayNewChaptersDays] days
	 * (0 = all unread), newest first. Older unread chapters stay in the full list behind «All».
	 */
	val updates = if (settings.isTrackerEnabled) {
		combine(
			trackingRepository.observeUpdatedManga(0, emptySet()),
			settings.observeAsFlow(AppSettings.KEY_TODAY_NEW_DAYS) { todayNewChaptersDays },
		) { list, days ->
			val freshFrom = if (days > 0) Instant.now().minus(days.toLong(), ChronoUnit.DAYS) else null
			val fresh = list.filter { track ->
				val date = track.lastChapterDate
				track.newChapters > 0 && (freshFrom == null || date == null || date >= freshFrom)
			}.take(UPDATES_LIMIT)
			// the grid card shows the new chapters count as its badge
			mangaListMapper.toListModelList(fresh.map { it.manga }, ListMode.GRID)
		}.withErrorHandling()
	} else {
		flowOf(emptyList())
	}.stateIn<List<MangaListModel>>(viewModelScope + Dispatchers.IO, SharingStarted.Eagerly, emptyList())

	/** The nearest expected chapters for the «Скоро выйдет» block (late ones only on its own screen) */
	val upcoming = MutableStateFlow<List<UpcomingItem>>(emptyList())

	init {
		loadUpcoming()
		// a finished check brings fresh chapter dates
		launchJob(Dispatchers.Default) {
			isCheckingUpdates.drop(1).filter { !it }.collect { loadUpcoming() }
		}
	}

	private fun loadUpcoming() = launchJob(Dispatchers.Default) {
		upcoming.value = getUpcoming().filterNot { it.forecast.isLate }.take(UPCOMING_LIMIT)
	}

	private companion object {

		const val UPCOMING_LIMIT = 3
		const val HISTORY_LIMIT = 13
		const val UPDATES_LIMIT = 20
	}
}
