package hanten.wre.app.today.ui

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import dagger.hilt.android.AndroidEntryPoint
import hanten.wre.app.R
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.prefs.TodayBlock
import hanten.wre.app.core.ui.sheet.BaseAdaptiveSheet
import hanten.wre.app.core.util.ext.consume
import hanten.wre.app.databinding.ItemTodayBlockBinding
import hanten.wre.app.databinding.SheetTodayConfigBinding
import javax.inject.Inject

/**
 * ⋮ → «Настроить «Сегодня»»: show, hide and reorder the blocks (drag by the handle) and pick how fresh
 * «New chapters» must be. Same look as the list options sheet; every change is saved at once and the
 * page redraws itself from the settings.
 */
@AndroidEntryPoint
class TodayConfigSheet : BaseAdaptiveSheet<SheetTodayConfigBinding>() {

	@Inject
	lateinit var settings: AppSettings

	private var touchHelper: ItemTouchHelper? = null

	override fun onCreateViewBinding(inflater: LayoutInflater, container: ViewGroup?) =
		SheetTodayConfigBinding.inflate(inflater, container, false)

	override fun onViewBindingCreated(binding: SheetTodayConfigBinding, savedInstanceState: Bundle?) {
		super.onViewBindingCreated(binding, savedInstanceState)
		val adapter = BlocksAdapter(settings.todayBlocksOrder.toMutableList())
		binding.recyclerViewBlocks.adapter = adapter
		touchHelper = ItemTouchHelper(ReorderCallback(adapter)).also {
			it.attachToRecyclerView(binding.recyclerViewBlocks)
		}
		binding.groupPeriod.check(
			when (settings.todayNewChaptersDays) {
				7 -> R.id.button_period_7
				0 -> R.id.button_period_all
				else -> R.id.button_period_30
			},
		)
		binding.groupPeriod.addOnButtonCheckedListener { _, checkedId, isChecked ->
			if (!isChecked) return@addOnButtonCheckedListener
			settings.todayNewChaptersDays = when (checkedId) {
				R.id.button_period_7 -> 7
				R.id.button_period_all -> 0
				else -> 30
			}
		}
	}

	override fun onApplyWindowInsets(v: View, insets: WindowInsetsCompat): WindowInsetsCompat {
		val typeMask = WindowInsetsCompat.Type.systemBars()
		viewBinding?.scrollView?.updatePadding(bottom = insets.getInsets(typeMask).bottom)
		return insets.consume(v, typeMask, bottom = true)
	}

	override fun onDestroyView() {
		touchHelper = null
		super.onDestroyView()
	}

	private inner class BlocksAdapter(
		val blocks: MutableList<TodayBlock>,
	) : RecyclerView.Adapter<BlockHolder>() {

		override fun getItemCount() = blocks.size

		override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = BlockHolder(
			ItemTodayBlockBinding.inflate(LayoutInflater.from(parent.context), parent, false),
		)

		override fun onBindViewHolder(holder: BlockHolder, position: Int) = holder.bind(blocks[position])

		fun move(from: Int, to: Int) {
			blocks.add(to, blocks.removeAt(from))
			notifyItemMoved(from, to)
		}
	}

	@SuppressLint("ClickableViewAccessibility")
	private inner class BlockHolder(
		private val binding: ItemTodayBlockBinding,
	) : RecyclerView.ViewHolder(binding.root) {

		private var block: TodayBlock? = null

		init {
			binding.switchVisible.setOnCheckedChangeListener { _, isChecked ->
				block?.let { settings.setTodayBlockVisible(it, isChecked) }
			}
			binding.imageViewReorder.setOnTouchListener { _, event ->
				if (event.actionMasked == MotionEvent.ACTION_DOWN) {
					touchHelper?.startDrag(this)
				}
				false
			}
		}

		fun bind(item: TodayBlock) {
			block = null
			binding.switchVisible.setText(item.titleResId)
			binding.switchVisible.setCompoundDrawablesRelativeWithIntrinsicBounds(item.iconResId, 0, 0, 0)
			binding.switchVisible.isChecked = settings.isTodayBlockVisible(item)
			block = item
		}
	}

	private inner class ReorderCallback(
		private val adapter: BlocksAdapter,
	) : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {

		override fun isLongPressDragEnabled() = true

		override fun onMove(
			recyclerView: RecyclerView,
			viewHolder: RecyclerView.ViewHolder,
			target: RecyclerView.ViewHolder,
		): Boolean {
			adapter.move(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
			return true
		}

		override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

		override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
			super.clearView(recyclerView, viewHolder)
			settings.todayBlocksOrder = adapter.blocks.toList()
		}
	}

	companion object {

		const val TAG = "TodayConfigSheet"
	}
}
