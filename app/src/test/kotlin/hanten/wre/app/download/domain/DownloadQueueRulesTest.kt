package hanten.wre.app.download.domain

import hanten.wre.app.download.data.entity.DownloadQueueEntity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadQueueRulesTest {

	private fun item(id: Long, isPaused: Boolean = false, mangaId: Long = id, vararg chapters: Long) =
		DownloadQueueEntity(
			id = id,
			mangaId = mangaId,
			chaptersIds = chapters,
			priority = id.toInt(),
			createdAt = 0L,
			isPaused = isPaused,
		)

	@Test
	fun `paused items are skipped`() {
		val queue = listOf(item(1, isPaused = true), item(2))
		assertEquals(2L, selectNextItem(queue, force = false) { true }?.id)
	}

	@Test
	fun `items waiting for their conditions are skipped`() {
		val queue = listOf(item(1), item(2))
		assertEquals(2L, selectNextItem(queue, force = false) { it.id == 2L }?.id)
		assertNull(selectNextItem(queue, force = false) { false })
	}

	@Test
	fun `forced start ignores conditions but prefers items that are not paused`() {
		val queue = listOf(item(1, isPaused = true), item(2))
		assertEquals(2L, selectNextItem(queue, force = true) { false }?.id)
	}

	@Test
	fun `forced start takes a paused item when everything is paused`() {
		val queue = listOf(item(1, isPaused = true), item(2, isPaused = true))
		assertEquals(1L, selectNextItem(queue, force = true) { false }?.id)
	}

	@Test
	fun `finished work removes only the rows it has covered`() {
		val queue = listOf(
			item(1, mangaId = 10, chapters = longArrayOf(1, 2)),
			item(2, mangaId = 10, chapters = longArrayOf(3)),
			item(3, mangaId = 11, chapters = longArrayOf(1)),
		)
		assertEquals(listOf(1L), findCompletedItems(queue, mangaId = 10, chaptersIds = longArrayOf(1, 2)).map { it.id })
	}

	@Test
	fun `pause keeps only the chapters that were being downloaded`() {
		assertArrayEquals(
			longArrayOf(1, 2, 3),
			mergeChaptersIds(listOf(longArrayOf(1, 2), null, longArrayOf(2, 3))),
		)
	}
}
