package hanten.wre.app.core.parser

import kotlinx.coroutines.Dispatchers
import okhttp3.Interceptor
import okhttp3.Response
import hanten.wre.app.core.cache.MemoryContentCache
import hanten.wre.app.core.exceptions.CloudFlareProtectedException
import hanten.wre.app.core.exceptions.InteractiveActionRequiredException
import hanten.wre.app.core.exceptions.ProxyConfigException
import hanten.wre.app.core.prefs.SourceSettings
import hanten.wre.app.parsers.MangaParser
import hanten.wre.app.parsers.MangaParserAuthProvider
import hanten.wre.app.parsers.config.ConfigKey
import hanten.wre.app.parsers.exception.AuthRequiredException
import hanten.wre.app.parsers.model.Favicons
import hanten.wre.app.parsers.model.Manga
import hanten.wre.app.parsers.model.MangaChapter
import hanten.wre.app.parsers.model.MangaListFilter
import hanten.wre.app.parsers.model.MangaListFilterCapabilities
import hanten.wre.app.parsers.model.MangaListFilterOptions
import hanten.wre.app.parsers.model.MangaPage
import hanten.wre.app.parsers.model.MangaParserSource
import hanten.wre.app.parsers.model.SortOrder
import hanten.wre.app.parsers.util.runCatchingCancellable
import hanten.wre.app.parsers.util.suspendlazy.suspendLazy

class ParserMangaRepository(
	private val parser: MangaParser,
	private val mirrorSwitcher: MirrorSwitcher,
	cache: MemoryContentCache,
) : CachingMangaRepository(cache), Interceptor {

	private val filterOptionsLazy = suspendLazy(Dispatchers.IO) {
		withMirrors {
			parser.getFilterOptions()
		}
	}

	override val source: MangaParserSource
		get() = parser.source

	override val sortOrders: Set<SortOrder>
		get() = parser.availableSortOrders

	override val filterCapabilities: MangaListFilterCapabilities
		get() = parser.filterCapabilities

	override var defaultSortOrder: SortOrder
		get() = getConfig().defaultSortOrder?.takeIf { it in sortOrders } ?: sortOrders.first()
		set(value) {
			getConfig().defaultSortOrder = value
		}

	var domain: String
		get() = parser.domain
		set(value) {
			getConfig()[parser.configKeyDomain] = value
		}

	val domains: Array<out String>
		get() = parser.configKeyDomain.presetValues

	override fun intercept(chain: Interceptor.Chain): Response = parser.intercept(chain)

	override suspend fun getList(offset: Int, order: SortOrder?, filter: MangaListFilter?): List<Manga> {
		return withMirrors(emptyIsValid = true) {
			parser.getList(offset, order ?: defaultSortOrder, filter ?: MangaListFilter.EMPTY)
		}
	}

	override suspend fun getPagesImpl(
		chapter: MangaChapter
	): List<MangaPage> = withMirrors {
		parser.getPages(chapter)
	}

	override suspend fun getPageUrl(page: MangaPage): String = withMirrors {
		parser.getPageUrl(page).also { result ->
			check(result.isNotEmpty()) { "Page url is empty" }
		}
	}

	override suspend fun getFilterOptions(): MangaListFilterOptions = filterOptionsLazy.get()

	suspend fun getFavicons(): Favicons = withMirrors {
		parser.getFavicons()
	}

	override suspend fun getRelatedMangaImpl(seed: Manga): List<Manga> = withMirrors(emptyIsValid = true) {
		parser.getRelatedManga(seed)
	}

	override suspend fun getDetailsImpl(manga: Manga): Manga = withMirrors {
		parser.getDetails(manga)
	}

	fun getAuthProvider(): MangaParserAuthProvider? = parser.authorizationProvider

	fun getRequestHeaders() = parser.getRequestHeaders()

	fun getConfigKeys(): List<ConfigKey<*>> = ArrayList<ConfigKey<*>>().also {
		parser.onCreateConfig(it)
	}

	fun getAvailableMirrors(): List<String> {
		return parser.configKeyDomain.presetValues.toList()
	}

	fun isSlowdownEnabled(): Boolean {
		return getConfig().isSlowdownEnabled
	}

	fun getConfig() = parser.config as SourceSettings

	private suspend fun <T : Any> withMirrors(emptyIsValid: Boolean = false, block: suspend () -> T): T {
		if (!mirrorSwitcher.isEnabled) {
			return block()
		}
		val initialResult = runCatchingCancellable { block() }
		if (initialResult.isValidResult(emptyIsValid)) {
			return initialResult.getOrThrow()
		}
		val newResult = mirrorSwitcher.trySwitchMirror(this, block)
		return newResult ?: initialResult.getOrThrow()
	}

	private fun Result<Any>.isValidResult(emptyIsValid: Boolean) = fold(
		onSuccess = {
			when {
				it !is Collection<*> -> true
				emptyIsValid -> true
				else -> it.isNotEmpty()
			}
		},
		onFailure = { it.isUserActionRequired() },
	)
}

/**
 * The site is alive but needs the user (check page, sign in, proxy): another mirror would not help,
 * and switching would hide the "resolve" button. The error may be thrown as is or wrapped.
 *
 * Except a bare [AuthRequiredException]: some parsers (Grouple) also report a plain 404 of a dead domain this way,
 * so mirrors are tried first. If none works, the original error is thrown and the sign in button is still shown.
 */
internal fun Throwable.isUserActionRequired(): Boolean = this !is AuthRequiredException && generateSequence(this) { it.cause }
	.take(MAX_CAUSE_DEPTH)
	.any {
		it is CloudFlareProtectedException ||
			it is AuthRequiredException ||
			it is InteractiveActionRequiredException ||
			it is ProxyConfigException
	}

private const val MAX_CAUSE_DEPTH = 8
