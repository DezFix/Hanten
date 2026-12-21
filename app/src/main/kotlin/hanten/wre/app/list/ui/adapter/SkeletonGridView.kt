package hanten.wre.app.list.ui.adapter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.view.ancestors
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import hanten.wre.app.core.util.ext.getThemeColor
import hanten.wre.app.core.util.ext.resolveDp
import com.google.android.material.R as materialR

/** Skeleton of a covers grid: as many columns as the list itself has. */
class SkeletonGridView @JvmOverloads constructor(
	context: Context,
	attrs: AttributeSet? = null,
) : View(context, attrs) {

	private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
		color = context.getThemeColor(materialR.attr.colorSurfaceContainerHighest)
	}
	private val gap = resources.resolveDp(16f)
	private val corner = resources.resolveDp(12f)
	private val lineHeight = resources.resolveDp(10f)

	override fun onDraw(canvas: Canvas) {
		super.onDraw(canvas)
		val recyclerView = ancestors.firstNotNullOfOrNull { it as? RecyclerView }
		val columns = (recyclerView?.layoutManager as? GridLayoutManager)?.spanCount?.coerceAtLeast(1) ?: return
		val coverWidth = (width - gap * (columns + 1)) / columns
		if (coverWidth <= 0f) return
		val coverHeight = coverWidth * COVER_RATIO
		var top = gap
		repeat(ROWS) {
			for (column in 0 until columns) {
				val left = gap + column * (coverWidth + gap)
				canvas.drawRoundRect(left, top, left + coverWidth, top + coverHeight, corner, corner, paint)
				val lineTop = top + coverHeight + lineHeight
				canvas.drawRoundRect(
					left, lineTop, left + coverWidth * 0.8f, lineTop + lineHeight, lineHeight / 2f, lineHeight / 2f, paint,
				)
			}
			top += coverHeight + lineHeight * 2f + gap
		}
	}

	private companion object {

		const val ROWS = 3
		const val COVER_RATIO = 18f / 13f
	}
}
