package hanten.wre.app.details

import hanten.wre.app.core.model.LocalNovelSource
import hanten.wre.app.core.util.ext.toLocalFileOrNull
import hanten.wre.app.details.data.MangaDetails
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.parsers.model.MangaChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** A book on the device has a plain path as its address, not a file:// uri (crash HANTEN-10) */
class LocalNovelDetailsTest {

	@Test
	fun plainPathIsKeptAsIs() {
		assertEquals(File(PATH), PATH.toLocalFileOrNull())
		assertNull("".toLocalFileOrNull())
	}

	@Test
	fun detailsOfBookOnDevice() {
		val chapter = MangaChapter(
			id = 1L,
			title = "1",
			number = 1f,
			volume = 0,
			url = "pdf://page/0",
			uploadDate = 0L,
			source = LocalNovelSource,
			scanlator = null,
			branch = null,
		)
		val details = MangaDetails(
			Manga(
				id = 1L,
				title = "Book",
				altTitle = null,
				url = PATH,
				publicUrl = PATH,
				rating = -1f,
				isNsfw = false,
				coverUrl = "",
				tags = emptySet(),
				state = null,
				author = null,
				largeCoverUrl = null,
				description = null,
				chapters = listOf(chapter),
				source = LocalNovelSource,
			),
		)
		assertEquals(listOf(chapter), details.allChapters)
		assertEquals(File(PATH), details.local?.file)
	}

	private companion object {

		const val PATH = "/storage/emulated/0/novels/Book #1 (100%).pdf"
	}
}
