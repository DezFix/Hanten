package hanten.wre.app.tracker.ui.updates

import android.content.res.Resources
import com.hannesdorfmann.adapterdelegates4.dsl.adapterDelegateViewBinding
import hanten.wre.app.R
import hanten.wre.app.core.model.getLocalizedTitle
import hanten.wre.app.core.util.ext.getQuantityStringSafe
import hanten.wre.app.databinding.ItemNewChaptersBinding
import hanten.wre.app.list.ui.model.ListModel
import hanten.wre.app.parsers.model.MangaChapter

interface NewChaptersListener {

	fun onItemClick(item: NewChaptersItem)

	fun onReadClick(item: NewChaptersItem)
}

fun newChaptersItemAD(
	listener: NewChaptersListener,
) = adapterDelegateViewBinding<NewChaptersItem, ListModel, ItemNewChaptersBinding>(
	{ inflater, parent -> ItemNewChaptersBinding.inflate(inflater, parent, false) },
) {

	itemView.setOnClickListener { listener.onItemClick(item) }
	binding.buttonRead.setOnClickListener { listener.onReadClick(item) }

	bind {
		val res = context.resources
		binding.imageViewCover.setImageAsync(item.coverUrl, item.manga.source)
		binding.textViewTitle.text = item.title
		val countText = res.getQuantityStringSafe(R.plurals.new_chapters, item.count, item.count)
		val range = chaptersRange(res, item.firstNew, item.lastNew)
		binding.textViewChapters.text = if (range != null) "$range · $countText" else countText
		val stoppedAt = item.stoppedAt
		binding.textViewProgress.text = when {
			stoppedAt != null -> res.getString(R.string.new_chapters_stopped_at, shortTitle(res, stoppedAt))
			item.isStarted -> res.getString(R.string.new_chapters_started)
			else -> res.getString(R.string.new_chapters_not_started)
		}
	}
}

/** «Гл. 610–612» when the chapters have numbers, otherwise the title of the newest one */
private fun chaptersRange(res: Resources, first: MangaChapter?, last: MangaChapter?): String? {
	if (last == null) return null
	val lastNum = last.numberString()
	val firstNum = first?.numberString()
	return when {
		lastNum == null -> last.getLocalizedTitle(res)
		firstNum == null || firstNum == lastNum -> res.getString(R.string.chapter_number, lastNum)
		else -> res.getString(R.string.chapter_number, "$firstNum–$lastNum")
	}
}

private fun shortTitle(res: Resources, chapter: MangaChapter): String {
	val num = chapter.numberString()
	return if (num != null) res.getString(R.string.chapter_number, num) else chapter.getLocalizedTitle(res)
}
