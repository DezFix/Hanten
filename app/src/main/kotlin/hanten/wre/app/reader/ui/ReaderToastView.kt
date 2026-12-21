package hanten.wre.app.reader.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.content.Context
import android.util.AttributeSet
import android.view.ViewPropertyAnimator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import androidx.annotation.StringRes
import androidx.core.view.isGone
import androidx.core.view.isVisible
import com.google.android.material.textview.MaterialTextView
import hanten.wre.app.R
import hanten.wre.app.core.util.ext.getAnimatorDuration
import hanten.wre.app.core.util.ext.isAnimationsEnabled

class ReaderToastView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
	defStyleAttr: Int = 0,
) : MaterialTextView(context, attrs, defStyleAttr) {

	private var currentAnimator: ViewPropertyAnimator? = null

	private var isHiding = false

	private var hideRunnable = Runnable {
		hide()
	}

	fun show(message: CharSequence) {
		removeCallbacks(hideRunnable)
		text = message
		showImpl()
	}

	fun show(@StringRes messageId: Int) {
		show(context.getString(messageId))
	}

	fun showTemporary(message: CharSequence, duration: Long) {
		show(message)
		postDelayed(hideRunnable, duration)
	}

	fun hide() {
		removeCallbacks(hideRunnable)
		hideImpl()
	}

	override fun onDetachedFromWindow() {
		removeCallbacks(hideRunnable)
		super.onDetachedFromWindow()
	}

	private fun showImpl() {
		if (isVisible && !isHiding && currentAnimator == null) {
			return // already shown: only the text has changed
		}
		// Continue from the current alpha if it was fading out, do not blink
		val startAlpha = if (isVisible) alpha else 0f
		currentAnimator?.setListener(null)?.cancel()
		clearAnimation()
		isHiding = false
		if (!context.isAnimationsEnabled) {
			currentAnimator = null
			alpha = 1f
			isVisible = true
			return
		}
		alpha = startAlpha
		isVisible = true
		currentAnimator = animate()
			.alpha(1f)
			.setInterpolator(DecelerateInterpolator())
			.setDuration(context.getAnimatorDuration(R.integer.config_shorterAnimTime))
			.setListener(
				object : AnimatorListenerAdapter() {
					override fun onAnimationEnd(animation: Animator) {
						currentAnimator = null
					}
				},
			)
	}

	private fun hideImpl() {
		if (isGone || isHiding) {
			return // a second call must not cut the running fade
		}
		currentAnimator?.setListener(null)?.cancel()
		clearAnimation()
		if (!context.isAnimationsEnabled) {
			currentAnimator = null
			isGone = true
			return
		}
		isHiding = true
		currentAnimator = animate()
			.alpha(0f)
			.setInterpolator(AccelerateInterpolator())
			.setDuration(context.getAnimatorDuration(R.integer.config_shorterAnimTime))
			.setListener(
				object : AnimatorListenerAdapter() {
					override fun onAnimationEnd(animation: Animator) {
						currentAnimator = null
						isHiding = false
						isGone = true
					}
				},
			)
	}
}
