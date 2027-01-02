package hanten.wre.app.novel.ui.reader.pdf

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.davemorrissey.labs.subscaleview.ImageSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import hanten.wre.app.core.util.ext.printStackTraceDebug
import hanten.wre.app.databinding.ItemPdfPageBinding
import hanten.wre.app.novel.data.pdf.PdfRendererHelper

class PdfPageAdapter(
	private val scope: CoroutineScope,
	private val getPdfHelper: () -> PdfRendererHelper?,
	private val isNightMode: () -> Boolean = { false },
	private val onPageClick: (() -> Unit)? = null,
) : RecyclerView.Adapter<PdfPageAdapter.PageViewHolder>() {

	private var pageCount: Int = 0

	fun setPageCount(count: Int) {
		if (pageCount != count) {
			pageCount = count
			notifyDataSetChanged()
		}
	}

	override fun getItemCount(): Int = pageCount

	override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PageViewHolder {
		val binding = ItemPdfPageBinding.inflate(LayoutInflater.from(parent.context), parent, false)
		return PageViewHolder(binding)
	}

	override fun onBindViewHolder(holder: PageViewHolder, position: Int) {
		val metrics = holder.itemView.resources.displayMetrics
		val recycler = holder.itemView.parent as? RecyclerView
		val availableWidth = (recycler?.width ?: metrics.widthPixels) -
			(recycler?.paddingLeft ?: 0) - (recycler?.paddingRight ?: 0)
		val targetWidth = availableWidth.takeIf { it > 0 } ?: metrics.widthPixels
		holder.bind(position, getPdfHelper(), targetWidth, isNightMode())
	}

	override fun onViewRecycled(holder: PageViewHolder) {
		super.onViewRecycled(holder)
		holder.recycle()
	}

	inner class PageViewHolder(val binding: ItemPdfPageBinding) : RecyclerView.ViewHolder(binding.root) {
		private var loadJob: Job? = null

		init {
			binding.root.setOnClickListener {
				onPageClick?.invoke()
			}
		}

		fun bind(position: Int, helper: PdfRendererHelper?, targetWidth: Int, nightMode: Boolean) {
			loadJob?.cancel()
			binding.imageViewPage.recycle()
			binding.imageViewPage.colorFilter = if (nightMode) NIGHT_FILTER else null
			binding.imageViewPage.minimumHeight = (targetWidth * 1.4f).toInt()

			if (helper == null) {
				binding.progressBarPage.isVisible = false
				return
			}
			binding.progressBarPage.isVisible = true

			loadJob = scope.launch {
				val bitmap = withContext(Dispatchers.Default) {
					try {
						helper.renderPage(position, targetWidth)
					} catch (e: CancellationException) {
						throw e
					} catch (e: Throwable) {
						e.printStackTraceDebug()
						null
					}
				}
				if (isActive) {
					binding.progressBarPage.isVisible = false
					if (bitmap != null) {
						binding.imageViewPage.minimumHeight = 0
						val height = (targetWidth.toFloat() * bitmap.height / bitmap.width)
							.toInt()
							.coerceAtLeast(1)
						binding.imageViewPage.updateHeight(height)
						// The bitmap belongs to the cache of the helper: the view must not recycle it,
						// or scrolling back shows a recycled page
						binding.imageViewPage.setImage(ImageSource.cachedBitmap(bitmap))
					}
				}
			}
		}

		fun recycle() {
			loadJob?.cancel()
			loadJob = null
			binding.imageViewPage.recycle()
			binding.progressBarPage.isVisible = false
		}
	}

	private fun android.view.View.updateHeight(height: Int) {
		val params = layoutParams ?: return
		if (params.height != height) {
			params.height = height
			layoutParams = params
		}
	}

	private companion object {
		val NIGHT_FILTER = ColorMatrixColorFilter(
			ColorMatrix(
				floatArrayOf(
					-1f, 0f, 0f, 0f, 255f,
					0f, -1f, 0f, 0f, 255f,
					0f, 0f, -1f, 0f, 255f,
					0f, 0f, 0f, 1f, 0f,
				),
			),
		)
	}
}
