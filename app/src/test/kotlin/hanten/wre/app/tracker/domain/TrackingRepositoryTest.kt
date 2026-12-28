package hanten.wre.app.tracker.domain

import android.content.Context
import hanten.wre.app.core.db.MangaDatabase
import hanten.wre.app.core.db.entity.MangaEntity
import hanten.wre.app.core.parser.MangaRepository
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.details.domain.ProgressUpdateUseCase
import hanten.wre.app.parsers.model.MangaState
import hanten.wre.app.tracker.data.TrackEntity
import hanten.wre.app.tracker.data.TrackWithManga
import hanten.wre.app.tracker.data.TracksDao
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class TrackingRepositoryTest {

	private fun track(id: Long, state: MangaState) = TrackWithManga(
		track = TrackEntity.create(id),
		manga = MangaEntity(
			id = id,
			title = "Title $id",
			altTitles = null,
			url = "/$id",
			publicUrl = "https://example.org/$id",
			rating = -1f,
			isNsfw = false,
			contentRating = null,
			coverUrl = "",
			largeCoverUrl = null,
			state = state.name,
			authors = null,
			source = "TEST",
		),
	)

	private fun repository(tracks: List<TrackWithManga>, skipFinished: Boolean): TrackingRepository {
		// Behaves like the real query: ordered by the last check time, LIMIT/OFFSET applied in SQL
		val dao = mock(TracksDao::class.java) { call ->
			if (call.method.name == "findAll") {
				tracks.drop(call.getArgument<Int>(0)).take(call.getArgument<Int>(1))
			} else {
				null
			}
		}
		val db = mock(MangaDatabase::class.java)
		`when`(db.getTracksDao()).thenReturn(dao)
		val settings = mock(AppSettings::class.java)
		`when`(settings.isTrackSkipFinished).thenReturn(skipFinished)
		return TrackingRepository(
			db = db,
			settings = settings,
			progressUpdateUseCase = mock(ProgressUpdateUseCase::class.java),
			context = mock(Context::class.java),
			mangaRepositoryFactory = mock(MangaRepository.Factory::class.java),
		)
	}

	private val finishedFirst = List(5) { track(it + 1L, MangaState.FINISHED) } +
		List(5) { track(it + 6L, MangaState.ONGOING) }

	@Test
	fun `finished titles at the head of the queue do not starve the others`() = runTest {
		val result = repository(finishedFirst, skipFinished = true).getTracks(offset = 0, limit = 3)
		assertEquals(listOf(6L, 7L, 8L), result.map { it.manga.id })
	}

	@Test
	fun `offset counts only the titles that are checked`() = runTest {
		val result = repository(finishedFirst, skipFinished = true).getTracks(offset = 3, limit = 3)
		assertEquals(listOf(9L, 10L), result.map { it.manga.id })
	}

	@Test
	fun `finished titles are checked when skipping is off`() = runTest {
		val result = repository(finishedFirst, skipFinished = false).getTracks(offset = 0, limit = 3)
		assertEquals(listOf(1L, 2L, 3L), result.map { it.manga.id })
	}
}
