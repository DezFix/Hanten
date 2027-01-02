package hanten.wre.app.local.ui

import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import hanten.wre.app.R
import hanten.wre.app.core.model.LocalNovelSource
import hanten.wre.app.core.model.toChipModel
import hanten.wre.app.core.nav.AppRouter
import hanten.wre.app.core.parser.MangaDataRepository
import hanten.wre.app.core.parser.MangaRepository
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.prefs.ListMode
import hanten.wre.app.core.ui.widgets.ChipsView
import hanten.wre.app.core.util.ext.MutableEventFlow
import hanten.wre.app.core.util.ext.call
import hanten.wre.app.core.util.ext.toLocalFileOrNull
import hanten.wre.app.explore.data.MangaSourcesRepository
import hanten.wre.app.explore.domain.ExploreRepository
import hanten.wre.app.filter.ui.FilterCoordinator
import hanten.wre.app.list.domain.ListFilterOption
import hanten.wre.app.list.domain.MangaListMapper
import hanten.wre.app.list.domain.QuickFilterListener
import hanten.wre.app.list.ui.model.EmptyState
import hanten.wre.app.list.ui.model.ListModel
import hanten.wre.app.list.ui.model.LoadingFooter
import hanten.wre.app.list.ui.model.LoadingState
import hanten.wre.app.list.ui.model.MangaListModel
import hanten.wre.app.list.ui.model.QuickFilter
import hanten.wre.app.list.ui.model.TipModel
import hanten.wre.app.local.data.LocalStorageChanges
import hanten.wre.app.local.data.LocalStorageManager
import hanten.wre.app.local.domain.DeleteLocalMangaUseCase
import hanten.wre.app.local.domain.model.LocalManga
import hanten.wre.app.novel.data.NovelStorageManager
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.remotelist.ui.RemoteListViewModel
import java.io.File
import javax.inject.Inject

@HiltViewModel
class LocalListViewModel @Inject constructor(
	savedStateHandle: SavedStateHandle,
	mangaRepositoryFactory: MangaRepository.Factory,
	filterCoordinator: FilterCoordinator,
	private val settings: AppSettings,
	mangaListMapper: MangaListMapper,
	private val deleteLocalMangaUseCase: DeleteLocalMangaUseCase,
	exploreRepository: ExploreRepository,
	@param:LocalStorageChanges private val localStorageChanges: SharedFlow<LocalManga?>,
	private val localStorageManager: LocalStorageManager,
	private val novelStorageManager: NovelStorageManager,
	sourcesRepository: MangaSourcesRepository,
	private val mangaDataRepository: MangaDataRepository,
) : RemoteListViewModel(
	savedStateHandle = savedStateHandle,
	mangaRepositoryFactory = mangaRepositoryFactory,
	filterCoordinator = filterCoordinator,
	settings = settings,
	mangaListMapper = mangaListMapper,
	exploreRepository = exploreRepository,
	sourcesRepository = sourcesRepository,
	mangaDataRepository = mangaDataRepository,
	localStorageChanges = localStorageChanges,
), SharedPreferences.OnSharedPreferenceChangeListener, QuickFilterListener {

	val onMangaRemoved = MutableEventFlow<Unit>()
	private val showInlineFilter: Boolean = savedStateHandle[AppRouter.KEY_IS_BOTTOMTAB] ?: false

	init {
		launchJob(Dispatchers.IO) {
			localStorageChanges
				.collect {
					loadList(filterCoordinator.snapshot(), append = false).join()
				}
		}
		settings.subscribe(this)
	}

	override suspend fun onBuildList(list: MutableList<ListModel>) {
		super.onBuildList(list)
		appendNovels(list)
		if (showInlineFilter) {
			createFilterHeader(maxCount = 16)?.let {
				list.add(0, it)
			}
		}
		if (!localStorageManager.hasExternalStoragePermission(isReadOnly = true)) {
			for (item in list) {
				if (item !is MangaListModel) {
					continue
				}
				val file = item.manga.url.toLocalFileOrNull() ?: continue
				if (localStorageManager.isOnExternalStorage(file)) {
					val tip = TipModel(
						key = "permission",
						title = R.string.external_storage,
						text = R.string.missing_storage_permission,
						icon = R.drawable.ic_storage,
						primaryButtonText = R.string.fix,
						secondaryButtonText = R.string.settings,
					)
					list.add(0, tip)
					return
				}
			}
		}
	}

	override fun setFilterOption(option: ListFilterOption, isApplied: Boolean) {
		if (option is ListFilterOption.Tag) {
			filterCoordinator.toggleTag(option.tag, isApplied)
		}
	}

	override fun toggleFilterOption(option: ListFilterOption) {
		if (option is ListFilterOption.Tag) {
			val tag = option.tag
			val isSelected = tag in filterCoordinator.snapshot().listFilter.tags
			filterCoordinator.toggleTag(option.tag, !isSelected)
		}
	}

	override fun clearFilter() = filterCoordinator.reset()

	override fun onCleared() {
		settings.unsubscribe(this)
		super.onCleared()
	}

	override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
		if (key == AppSettings.KEY_LOCAL_MANGA_DIRS) {
			onRefresh()
		}
	}

	fun delete(ids: Set<Long>) {
		launchLoadingJob(Dispatchers.IO) {
			val novels = novelStorageManager.getAllNovels().filter { it.id in ids }
			for (novel in novels) {
				(novel.url.toLocalFileOrNull() ?: File(novel.url)).delete()
			}
			val mangaIds = ids - novels.mapTo(HashSet<Long>()) { it.id }
			if (mangaIds.isNotEmpty()) {
				deleteLocalMangaUseCase(mangaIds)
			}
			if (novels.isNotEmpty()) {
				mangaDataRepository.cleanupLocalManga()
			}
			onMangaRemoved.call(Unit)
			onRefresh()
		}
	}

	fun importNovels(uris: List<Uri>) {
		launchJob(Dispatchers.IO) {
			for (uri in uris) {
				novelStorageManager.importNovel(uri)
			}
			onRefresh()
		}
	}

	override suspend fun mapMangaList(
		destination: MutableCollection<in ListModel>,
		manga: Collection<Manga>,
		mode: ListMode
	) = mangaListMapper.toListModelList(destination, manga, mode, MangaListMapper.NO_SAVED)

	override fun createEmptyState(canResetFilter: Boolean): EmptyState = if (canResetFilter) {
		super.createEmptyState(true)
	} else {
		EmptyState(
			icon = R.drawable.ic_empty_local,
			textPrimary = R.string.text_local_holder_primary,
			textSecondary = R.string.text_local_holder_secondary,
			actionStringRes = R.string._import,
		)
	}

	private suspend fun appendNovels(list: MutableList<ListModel>) {
		if (list.any { it is LoadingState || (it is MangaListModel && it.manga.source == LocalNovelSource) }) {
			return
		}
		val filter = filterCoordinator.snapshot().listFilter
		// Local books have no tags, so they never match a tag filter
		if (filter.tags.isNotEmpty()) {
			return
		}
		val query = filter.query?.trim().orEmpty()
		val novels = novelStorageManager.getAllNovels().filter {
			query.isEmpty() || LocalManga(it, File(it.url)).isMatchesQuery(query)
		}
		if (novels.isEmpty()) {
			return
		}
		list.removeAll { it is EmptyState }
		val models = ArrayList<MangaListModel>(novels.size)
		mangaListMapper.toListModelList(models, novels, settings.listMode, MangaListMapper.NO_SAVED)
		val footerIndex = list.indexOfFirst { it is LoadingFooter }
		list.addAll(if (footerIndex < 0) list.size else footerIndex, models)
	}

	private suspend fun createFilterHeader(maxCount: Int): QuickFilter? {
		val appliedTags = filterCoordinator.snapshot().listFilter.tags
		val availableTags = repository.getFilterOptions().availableTags
		if (appliedTags.isEmpty() && availableTags.size < 3) {
			return null
		}
		val result = ArrayList<ChipsView.ChipModel>(minOf(availableTags.size, maxCount))
		appliedTags.mapTo(result) { tag ->
			ListFilterOption.Tag(tag).toChipModel(isChecked = true)
		}
		for (tag in availableTags) {
			if (result.size >= maxCount) {
				break
			}
			if (tag in appliedTags) {
				continue
			}
			result.add(ListFilterOption.Tag(tag).toChipModel(isChecked = false))
		}
		return QuickFilter(result)
	}
}
