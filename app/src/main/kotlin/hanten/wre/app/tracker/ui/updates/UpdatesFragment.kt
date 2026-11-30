package hanten.wre.app.tracker.ui.updates

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import androidx.appcompat.view.ActionMode
import androidx.core.view.MenuProvider
import androidx.fragment.app.viewModels
import dagger.hilt.android.AndroidEntryPoint
import hanten.wre.app.R
import hanten.wre.app.core.nav.router
import hanten.wre.app.core.ui.list.ListSelectionController
import hanten.wre.app.core.util.ext.addMenuProvider
import hanten.wre.app.core.util.ext.observe
import hanten.wre.app.databinding.FragmentListBinding
import hanten.wre.app.list.ui.MangaListFragment

/**
 * «New chapters»: like the library (⋮ → list options: compact, detailed or grid, sort order, grouping by day).
 * Pull down checks for new chapters; select titles to mark them read.
 */
@AndroidEntryPoint
class UpdatesFragment : MangaListFragment() {

	override val viewModel by viewModels<UpdatesViewModel>()

	override fun onViewBindingCreated(binding: FragmentListBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		addMenuProvider(UpdatesMenuProvider())
		viewModel.isRunning.observe(viewLifecycleOwner) { isRunning ->
			viewBinding?.swipeRefreshLayout?.isRefreshing = isRunning
		}
	}

	override fun onScrolledToEnd() = Unit

	override fun onCreateActionMode(
		controller: ListSelectionController,
		menuInflater: MenuInflater,
		menu: Menu,
	): Boolean {
		menuInflater.inflate(R.menu.mode_new_chapters, menu)
		return super.onCreateActionMode(controller, menuInflater, menu)
	}

	override fun onActionItemClicked(controller: ListSelectionController, mode: ActionMode?, item: MenuItem): Boolean {
		return when (item.itemId) {
			R.id.action_mark_read -> {
				viewModel.markAsRead(controller.snapshot())
				mode?.finish()
				true
			}

			else -> super.onActionItemClicked(controller, mode, item)
		}
	}

	private inner class UpdatesMenuProvider : MenuProvider {

		override fun onCreateMenu(menu: Menu, menuInflater: MenuInflater) {
			menuInflater.inflate(R.menu.opt_new_chapters, menu)
		}

		override fun onMenuItemSelected(menuItem: MenuItem): Boolean = when (menuItem.itemId) {
			R.id.action_update -> {
				viewModel.onRefresh()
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
}
