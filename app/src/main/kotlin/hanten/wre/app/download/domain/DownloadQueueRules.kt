package hanten.wre.app.download.domain

import hanten.wre.app.download.data.entity.DownloadQueueEntity

/**
 * Picks the queue item to start. [force] is the explicit «start the queue» button: it ignores Wi-Fi, charging and
 * off-peak conditions, and takes a paused item only when there is nothing else to start.
 */
internal inline fun selectNextItem(
	queue: List<DownloadQueueEntity>,
	force: Boolean,
	canRun: (DownloadQueueEntity) -> Boolean,
): DownloadQueueEntity? = if (force) {
	queue.firstOrNull { !it.isPaused } ?: queue.firstOrNull()
} else {
	queue.firstOrNull { !it.isPaused && canRun(it) }
}

/** Queue items fully covered by a finished work; other items of the same title must stay in the queue. */
internal fun findCompletedItems(
	queue: List<DownloadQueueEntity>,
	mangaId: Long,
	chaptersIds: LongArray,
): List<DownloadQueueEntity> {
	val done = chaptersIds.toHashSet()
	return queue.filter { item -> item.mangaId == mangaId && item.chaptersIds.all { it in done } }
}

/** Chapters requested by several works of one title, without duplicates. */
internal fun mergeChaptersIds(works: List<LongArray?>): LongArray =
	works.filterNotNull().flatMap { it.asList() }.distinct().toLongArray()
