package hanten.wre.app.reader.domain

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EdgeBoundsTest {

	@Test
	fun cropsSideBarWhenTopIsMostlyBlank() = assertArrayEquals(
		intArrayOf(0, 0, 720, 9000),
		EdgeDetector.resolveBounds(1000, 9000, left = 0, top = -1, right = 280, bottom = 0),
	)

	@Test
	fun keepsMostlyEmptyPage() = assertNull(
		EdgeDetector.resolveBounds(1000, 9000, left = -1, top = 0, right = 0, bottom = 0),
	)

	@Test
	fun nothingToCrop() = assertNull(
		EdgeDetector.resolveBounds(1000, 1500, left = 0, top = 0, right = 0, bottom = 0),
	)

	@Test
	fun cropsAllSides() = assertArrayEquals(
		intArrayOf(10, 20, 970, 1460),
		EdgeDetector.resolveBounds(1000, 1500, left = 10, top = 20, right = 30, bottom = 40),
	)
}
