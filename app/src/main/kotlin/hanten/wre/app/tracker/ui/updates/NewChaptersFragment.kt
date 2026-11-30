package hanten.wre.app.tracker.ui.updates

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.view.MenuProvider
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dagger.hilt.android.AndroidEntryPoint
import hanten.wre.app.R
import hanten.wre.app.core.exceptions.resolve.SnackbarErrorObserver
import hanten.wre.app.core.nav.ReaderIntent
import hanten.wre.app.core.nav.router
import hanten.wre.app.core.ui.BaseFragment
import hanten.wre.app.core.ui.BaseListAdapter
import hanten.wre.app.core.ui.list.RecyclerScrollKeeper
import hanten.wre.app.core.ui.util.RecyclerViewOwner
import hanten.wre.app.core.ui.util.ReversibleActionObserver
import hanten.wre.app.core.util.ext.addMenuProvider
import hanten.wre.app.core.util.ext.consumeAll
import hanten.wre.app.core.util.ext.observe
import hanten.wre.app.core.util.ext.observeEvent
import hanten.wre.app.databinding.FragmentListBinding
import hanten.wre.app.list.ui.adapter.ListItemType
import hanten.wre.app.list.ui.adapter.ListStateHolderListener
import hanten.wre.app.list.ui.adapter.emptyStateListAD
import hanten.wre.app.list.ui.adapter.errorStateListAD
import hanten.wre.app.list.ui.adapter.listHeaderAD
import hanten.wre.app.list.ui.adapter.loadingStateAD
import hanten.wre.app.list.ui.model.ListModel
import hanten.wre.app.list.ui.model.MangaListModel
import hanten.wre.app.list.ui.GridSpanResolver
import hanten.wre.app.list.ui.adapter.mangaGridItemAD
import hanten.wre.app.list.ui.size.DynamicItemSizeResolver
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.ui.list.OnListItemClickListener
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import javax.inject.Inject

/** Plain list of titles with unread new chapters; swipe a row to mark it read (with undo). */
@AndroidEntryPoint
class NewChaptersFragment :
	BaseFragment<FragmentListBinding>(),
	RecyclerViewOwner,
	NewChaptersListener,
	ListStateHolderListener {

	private val viewModel by viewModels<NewChaptersViewModel>()

	@Inject
	lateinit var settings: AppSettings

	override val recyclerView: RecyclerView?
		get() = viewBinding?.recyclerView

	override fun onCreateViewBinding(
		inflater: LayoutInflater,
		container: ViewGroup?,
	) = FragmentListBinding.inflate(inflater, container, false)

	override fun onViewBindingCreated(binding: FragmentListBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		val gridListener = object : OnListItemClickListener<MangaListModel> {
			override fun onItemClick(item: MangaListModel, view: View) {
				router.openDetails(item.toMangaWithOverride(), itemView = view)
			}
		}
		val sizeResolver = DynamicItemSizeResolver(resources, viewLifecycleOwner, settings, adjustWidth = false)
		val adapter = BaseListAdapter<ListModel>()
			.addDelegate(ListItemType.FEED, newChaptersItemAD(this))
			.addDelegate(ListItemType.MANGA_GRID, mangaGridItemAD(sizeResolver, gridListener))
			.addDelegate(ListItemType.HEADER, listHeaderAD(null))
			.addDelegate(ListItemType.STATE_LOADING, loadingStateAD())
			.addDelegate(ListItemType.STATE_EMPTY, emptyStateListAD(this))
			.addDelegate(ListItemType.STATE_ERROR, errorStateListAD(this))
		with(binding.recyclerView) {
			this.adapter = adapter
			RecyclerScrollKeeper(this).attach()
		}
		val spanResolver = GridSpanResolver(resources)
		viewModel.isGrid.observe(viewLifecycleOwner) { isGrid -> applyLayout(binding.recyclerView, adapter, spanResolver, isGrid) }
		ItemTouchHelper(SwipeCallback(adapter)).attachToRecyclerView(binding.recyclerView)
		binding.swipeRefreshLayout.setOnRefreshListener { viewModel.update() }
		addMenuProvider(MenuProviderImpl())

		viewModel.content.observe(viewLifecycleOwner, adapter)
		viewModel.isRunning.observe(viewLifecycleOwner) { binding.swipeRefreshLayout.isRefreshing = it }
		viewModel.onError.observeEvent(viewLifecycleOwner, SnackbarErrorObserver(binding.recyclerView, this))
		viewModel.onActionDone.observeEvent(viewLifecycleOwner, ReversibleActionObserver(binding.recyclerView))
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		val barsInsets = insets.getInsets(typeMask)
		val paddingVertical = resources.getDimensionPixelSize(R.dimen.list_spacing_normal)
		viewBinding?.recyclerView?.setPadding(
			barsInsets.left,
			paddingVertical,
			barsInsets.right,
			barsInsets.bottom + paddingVertical,
		)
		return insets.consumeAll(typeMask)
	}

	/** List: one row per title. Grid: library-like covers, day headers span the whole width. */
	private fun applyLayout(
		rv: RecyclerView,
		adapter: BaseListAdapter<ListModel>,
		spanResolver: GridSpanResolver,
		isGrid: Boolean,
	) {
		rv.removeOnLayoutChangeListener(spanResolver)
		if (isGrid) {
			val lm = GridLayoutManager(rv.context, spanResolver.spanCount)
			lm.spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
				override fun getSpanSize(position: Int): Int {
					return if (adapter.getItemViewType(position) == ListItemType.MANGA_GRID.ordinal) 1 else lm.spanCount
				}
			}
			rv.layoutManager = lm
			rv.addOnLayoutChangeListener(spanResolver)
			spanResolver.setGridSize(settings.gridSize / 100f, rv)
		} else {
			rv.layoutManager = LinearLayoutManager(rv.context, RecyclerView.VERTICAL, false)
		}
	}

	private fun showViewModeDialog() {
		val current = if (settings.isNewChaptersGrid) 1 else 0
		MaterialAlertDialogBuilder(requireContext())
			.setTitle(R.string.new_chapters_view)
			.setSingleChoiceItems(
				arrayOf(getString(R.string.new_chapters_view_list), getString(R.string.new_chapters_view_grid)),
				current,
			) { dialog, which ->
				viewModel.setGrid(which == 1)
				dialog.dismiss()
			}
			.setNegativeButton(android.R.string.cancel, null)
			.show()
	}

	override fun onItemClick(item: NewChaptersItem) {
		router.openDetails(item.toMangaWithOverride())
	}

	override fun onReadClick(item: NewChaptersItem) {
		val intent = ReaderIntent.Builder(requireContext())
			.manga(item.toMangaWithOverride())
			.branch(item.branch)
			.state(item.readState)
			.build()
		router.openReader(intent)
	}

	override fun onRetryClick(error: Throwable) = Unit

	override fun onEmptyActionClick() = viewModel.update()

	private inner class MenuProviderImpl : MenuProvider {

		override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
			menuInflater.inflate(R.menu.opt_new_chapters, menu)
		}

		override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
			R.id.action_update -> {
				viewModel.update()
				true
			}

			R.id.action_view_mode -> {
				showViewModeDialog()
				true
			}

			R.id.action_mark_all_read -> {
				viewModel.markAllAsRead()
				true
			}

			R.id.action_check_history -> {
				router.openFeed()
				true
			}

			else -> false
		}
	}

	private inner class SwipeCallback(
		private val adapter: BaseListAdapter<ListModel>,
	) : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {

		override fun getSwipeDirs(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder): Int {
			return if (itemAt(viewHolder) != null) super.getSwipeDirs(recyclerView, viewHolder) else 0
		}

		override fun onMove(
			recyclerView: RecyclerView,
			viewHolder: RecyclerView.ViewHolder,
			target: RecyclerView.ViewHolder,
		): Boolean = false

		override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
			val item = itemAt(viewHolder) ?: return
			viewModel.markAsRead(item)
		}

		private fun itemAt(viewHolder: RecyclerView.ViewHolder): NewChaptersItem? {
			return adapter.items.getOrNull(viewHolder.bindingAdapterPosition) as? NewChaptersItem
		}
	}
}
