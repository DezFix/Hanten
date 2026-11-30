package hanten.wre.app.tracker.ui.updates

import hanten.wre.app.core.model.withOverride
import hanten.wre.app.core.ui.model.MangaOverride
import hanten.wre.app.list.ui.ListModelDiffCallback
import hanten.wre.app.list.ui.model.ListModel
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.parsers.model.MangaChapter
import hanten.wre.app.parsers.util.ifNullOrEmpty
import hanten.wre.app.reader.ui.ReaderState

/**
 * One title in the «New chapters» list: which chapters came out and where the reader stopped.
 * [readState] is the first unread new chapter when the previous one was finished, null = resume as usual.
 */
data class NewChaptersItem(
	val manga: Manga,
	private val override: MangaOverride?,
	val count: Int,
	val firstNew: MangaChapter?,
	val lastNew: MangaChapter?,
	val stoppedAt: MangaChapter?,
	val isStarted: Boolean,
	val branch: String?,
	val readState: ReaderState?,
) : ListModel {

	val coverUrl: String?
		get() = override?.coverUrl.ifNullOrEmpty { manga.coverUrl }

	val title: String
		get() = override?.title.ifNullOrEmpty { manga.title }

	fun toMangaWithOverride() = manga.withOverride(override)

	override fun areItemsTheSame(other: ListModel): Boolean {
		return other is NewChaptersItem && other.manga.id == manga.id
	}

	override fun getChangePayload(previousState: ListModel): Any? = when {
		previousState !is NewChaptersItem -> null
		previousState.count != count || previousState.stoppedAt != stoppedAt -> ListModelDiffCallback.PAYLOAD_ANYTHING_CHANGED
		else -> super.getChangePayload(previousState)
	}
}
