package hanten.wre.app.list.ui.adapter

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.view.View
import androidx.core.view.isVisible
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegate
import hanten.wre.app.R
import hanten.wre.app.core.prefs.AnimationLevel
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.core.util.ext.isAnimationsEnabled
import hanten.wre.app.list.ui.model.ListModel
import hanten.wre.app.list.ui.model.LoadingState

/**
 * Hanten 3.0: skeleton rows instead of a spinner (pulsing with FULL animations, static with REDUCED);
 * with animations OFF the old spinner is shown.
 * The skeleton appears after a short delay: local lists are usually ready by then, so it doesn't just flash.
 * [isGridAware]: show cover tiles instead of rows when the list is a grid.
 */
fun loadingStateAD(isGridAware: Boolean = false) = adapterDelegate<LoadingState, ListModel>(R.layout.item_loading_state) {

	val skeleton = findViewById<View>(R.id.layout_skeleton)
	val rows = findViewById<View>(R.id.layout_skeleton_rows)
	val grid = findViewById<View>(R.id.view_skeleton_grid)
	val progress = findViewById<View>(R.id.progress)
	var pulse: ValueAnimator? = null

	bind {
		val level = if (context.isAnimationsEnabled) {
			val raw = PreferenceManager.getDefaultSharedPreferences(context)
				.getString(AppSettings.KEY_ANIMATIONS, null)
			AnimationLevel.entries.find { it.name == raw } ?: AnimationLevel.FULL
		} else {
			AnimationLevel.OFF
		}
		skeleton.isVisible = level != AnimationLevel.OFF
		progress.isVisible = level == AnimationLevel.OFF
		pulse?.cancel()
		skeleton.animate().cancel()
		skeleton.alpha = 0f
		if (level != AnimationLevel.OFF) {
			skeleton.animate().alpha(1f).setStartDelay(APPEAR_DELAY).setDuration(APPEAR_DURATION).start()
		}
		pulse = if (level == AnimationLevel.FULL) {
			ObjectAnimator.ofFloat(skeleton, View.ALPHA, 1f, 0.45f).apply {
				startDelay = APPEAR_DELAY + APPEAR_DURATION
				duration = 800L
				repeatMode = ValueAnimator.REVERSE
				repeatCount = ValueAnimator.INFINITE
				start()
			}
		} else {
			null
		}
	}

	onViewAttachedToWindow {
		val layoutManager = (itemView.parent as? RecyclerView)?.layoutManager
		val isGrid = isGridAware && layoutManager is GridLayoutManager
		rows.isVisible = !isGrid
		grid.isVisible = isGrid
		pulse?.resume()
	}

	onViewDetachedFromWindow { pulse?.pause() }

	onViewRecycled {
		skeleton.animate().cancel()
		pulse?.cancel()
		pulse = null
	}
}

private const val APPEAR_DELAY = 300L
private const val APPEAR_DURATION = 150L
