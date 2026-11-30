package hanten.wre.app.core.prefs

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.ActivityInfo
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.FloatRange
import androidx.appcompat.app.AppCompatDelegate
import androidx.collection.ArraySet
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import androidx.documentfile.provider.DocumentFile
import androidx.preference.PreferenceManager
import dagger.hilt.android.qualifiers.ApplicationContext
import hanten.wre.app.R
import hanten.wre.app.core.model.ZoomMode
import hanten.wre.app.core.network.DoHProvider
import hanten.wre.app.core.util.ext.connectivityManager
import hanten.wre.app.core.util.ext.getEnumValue
import hanten.wre.app.core.util.ext.observeChanges
import hanten.wre.app.core.util.ext.putAll
import hanten.wre.app.core.util.ext.putEnumValue
import hanten.wre.app.core.util.ext.takeIfReadable
import hanten.wre.app.core.util.ext.toUriOrNull
import hanten.wre.app.explore.data.SourcesSortOrder
import hanten.wre.app.list.domain.ListSortOrder
import hanten.wre.app.reader.domain.ReaderColorFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import hanten.wre.app.parsers.model.SortOrder
import hanten.wre.app.parsers.util.find
import hanten.wre.app.parsers.util.mapNotNullToSet
import hanten.wre.app.parsers.util.mapToSet
import hanten.wre.app.parsers.util.nullIfEmpty
import java.io.File
import java.net.Proxy
import java.util.EnumSet
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AppSettings @Inject constructor(@ApplicationContext private val context: Context) {

	private val prefs = PreferenceManager.getDefaultSharedPreferences(context)
	private val connectivityManager = context.connectivityManager
	private val mangaListBadgesDefault = ArraySet(context.resources.getStringArray(R.array.values_list_badges))

	var listMode: ListMode
		get() = prefs.getEnumValue(KEY_LIST_MODE, ListMode.GRID)
		set(value) = prefs.edit { putEnumValue(KEY_LIST_MODE, value) }

	val theme: Int
		get() = prefs.getString(KEY_THEME, null)?.toIntOrNull()
			?: AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM

	var colorScheme: ColorScheme
		get() = prefs.getEnumValue(KEY_COLOR_THEME, ColorScheme.default)
		set(value) = prefs.edit { putEnumValue(KEY_COLOR_THEME, value) }

	/** Hanten 3.0: how much motion the UI shows (cover flight, theme reveal, petals, skeleton pulse). */
	val animationLevel: AnimationLevel
		get() = prefs.getEnumValue(KEY_ANIMATIONS, AnimationLevel.FULL)

	/** Hanten 3.0: small surprises (sakura, shake for a random title, night reminder...). */
	val isEasterEggsEnabled: Boolean
		get() = prefs.getBoolean(KEY_EASTER_EGGS, true)

	/** The Retro theme appears in the theme list only after the volume-key code. */
	var isRetroThemeUnlocked: Boolean
		get() = prefs.getBoolean(KEY_RETRO_UNLOCKED, false)
		set(value) = prefs.edit { putBoolean(KEY_RETRO_UNLOCKED, value) }

	/** The theme that was on before the Retro code, to go back to it with the same code. */
	var colorSchemeBeforeRetro: ColorScheme
		get() = prefs.getEnumValue(KEY_THEME_BEFORE_RETRO, ColorScheme.default)
		set(value) = prefs.edit { putEnumValue(KEY_THEME_BEFORE_RETRO, value) }

	val isAmoledTheme: Boolean
		get() = prefs.getBoolean(KEY_THEME_AMOLED, false)

	/** Accent override: "theme" keeps the color scheme's own accent. */
	val accentColor: String
		get() = prefs.getString(KEY_ACCENT_COLOR, null) ?: "theme"

	/** Corner rounding: small / medium / large. */
	val cornerStyle: String
		get() = prefs.getString(KEY_CORNER_STYLE, null) ?: "medium"

	var mainNavItems: List<NavItem>
		get() {
			val raw = prefs.getString(KEY_NAV_MAIN, null)?.split(',')
			return if (raw.isNullOrEmpty()) {
				listOf(NavItem.TODAY, NavItem.FAVORITES, NavItem.EXPLORE, NavItem.MORE)
			} else {
				val items = raw.mapNotNull { x -> NavItem.entries.find(x) }.toMutableList()
				if (NavItem.MORE !in items) {
					// saved by 2.x / Kotatsu (e.g. restored from an old backup): settings live only in
					// the More tab in 3.0, so add More (and Today, the 3.0 home) or settings are unreachable
					if (NavItem.TODAY !in items) items.add(0, NavItem.TODAY)
					while (items.size >= NAV_MAX_ITEMS) items.removeAt(items.lastIndex)
					items.add(NavItem.MORE)
				}
				items
			}
		}
		set(value) {
			prefs.edit {
				putString(KEY_NAV_MAIN, value.joinToString(",") { it.name })
			}
		}

	val isNavLabelsVisible: Boolean
		get() = prefs.getBoolean(KEY_NAV_LABELS, true)

	val isNavBarPinned: Boolean
		get() = prefs.getBoolean(KEY_NAV_PINNED, false)

	val isMainFabEnabled: Boolean
		get() = prefs.getBoolean(KEY_MAIN_FAB, true)

	var gridSize: Int
		get() = prefs.getInt(KEY_GRID_SIZE, 100)
		set(value) = prefs.edit { putInt(KEY_GRID_SIZE, value) }

	var gridSizePages: Int
		get() = prefs.getInt(KEY_GRID_SIZE_PAGES, 100)
		set(value) = prefs.edit { putInt(KEY_GRID_SIZE_PAGES, value) }

	val isQuickFilterEnabled: Boolean
		get() = prefs.getBoolean(KEY_QUICK_FILTER, true)

	val isDescriptionExpanded: Boolean
		get() = !prefs.getBoolean(KEY_COLLAPSE_DESCRIPTION, true)

	var historyListMode: ListMode
		get() = prefs.getEnumValue(KEY_LIST_MODE_HISTORY, listMode)
		set(value) = prefs.edit { putEnumValue(KEY_LIST_MODE_HISTORY, value) }

	var suggestionsListMode: ListMode
		get() = prefs.getEnumValue(KEY_LIST_MODE_SUGGESTIONS, listMode)
		set(value) = prefs.edit { putEnumValue(KEY_LIST_MODE_SUGGESTIONS, value) }

	var favoritesListMode: ListMode
		get() = prefs.getEnumValue(KEY_LIST_MODE_FAVORITES, listMode)
		set(value) = prefs.edit { putEnumValue(KEY_LIST_MODE_FAVORITES, value) }

	var isNsfwContentDisabled: Boolean
		get() = prefs.getBoolean(KEY_DISABLE_NSFW, true)
		
		set(value) = prefs.edit { putBoolean(KEY_DISABLE_NSFW, value) }

	var appLocales: LocaleListCompat
		get() {
			val raw = prefs.getString(KEY_APP_LOCALE, null)
			return LocaleListCompat.forLanguageTags(raw)
		}
		set(value) {
			prefs.edit {
				putString(KEY_APP_LOCALE, value.toLanguageTags())
			}
		}

	var isReaderDoubleOnLandscape: Boolean
		get() = prefs.getBoolean(KEY_READER_DOUBLE_PAGES, false)
		set(value) = prefs.edit { putBoolean(KEY_READER_DOUBLE_PAGES, value) }

	var isReaderDoubleOnFoldable: Boolean
		get() = prefs.getBoolean(KEY_READER_DOUBLE_FOLDABLE, false)
		set(value) = prefs.edit { putBoolean(KEY_READER_DOUBLE_FOLDABLE, value) }

	@get:FloatRange(0.0, 1.0)
	var readerDoublePagesSensitivity: Float
		get() = prefs.getFloat(KEY_READER_DOUBLE_PAGES_SENSITIVITY, 0.5f)
		set(@FloatRange(0.0, 1.0) value) = prefs.edit { putFloat(KEY_READER_DOUBLE_PAGES_SENSITIVITY, value) }

	val readerScreenOrientation: Int
		get() = prefs.getString(KEY_READER_ORIENTATION, null)?.toIntOrNull()
			?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED

	val isReaderVolumeButtonsEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_VOLUME_BUTTONS, false)

	val isReaderZoomButtonsEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_ZOOM_BUTTONS, false)

	val isReaderControlAlwaysLTR: Boolean
		get() = prefs.getBoolean(KEY_READER_CONTROL_LTR, false)

	val isReaderNavigationInverted: Boolean
		get() = prefs.getBoolean(KEY_READER_NAVIGATION_INVERTED, false)

	val isReaderFullscreenEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_FULLSCREEN, true)

	val isReaderOptimizationEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_OPTIMIZE, false)

	val readerControls: Set<ReaderControl>
		get() = prefs.getStringSet(KEY_READER_CONTROLS, null)?.mapNotNullTo(EnumSet.noneOf(ReaderControl::class.java)) {
			ReaderControl.entries.find(it)
		} ?: ReaderControl.DEFAULT

	val isOfflineCheckDisabled: Boolean
		get() = prefs.getBoolean(KEY_OFFLINE_DISABLED, false)

	var isAllFavouritesVisible: Boolean
		get() = prefs.getBoolean(KEY_ALL_FAVOURITES_VISIBLE, true)
		set(value) = prefs.edit { putBoolean(KEY_ALL_FAVOURITES_VISIBLE, value) }

	/** Library opens on folders (categories as cards) or on the flat list of all titles. */
	var isLibraryFoldersMode: Boolean
		get() = prefs.getBoolean(KEY_LIBRARY_FOLDERS_MODE, true)
		set(value) = prefs.edit { putBoolean(KEY_LIBRARY_FOLDERS_MODE, value) }

	/** Local profile: kept on the device only and saved with the settings in backups. */
	var profileName: String?
		get() = prefs.getString(KEY_PROFILE_NAME, null)?.takeIf { it.isNotBlank() }
		set(value) = prefs.edit { putString(KEY_PROFILE_NAME, value?.trim()) }

	var profileAvatar: Int
		get() = prefs.getInt(KEY_PROFILE_AVATAR, 0)
		set(value) = prefs.edit { putInt(KEY_PROFILE_AVATAR, value) }

	var profileColor: Int
		get() = prefs.getInt(KEY_PROFILE_COLOR, 0)
		set(value) = prefs.edit { putInt(KEY_PROFILE_COLOR, value) }

	/** Profile showcase: up to 3 manga ids, in order (Hanten 3.0). */
	var profileShowcase: List<Long>
		get() = prefs.getString(KEY_PROFILE_SHOWCASE, null)
			?.split(',')
			?.mapNotNull { it.trim().toLongOrNull() }
			.orEmpty()
		set(value) = prefs.edit { putString(KEY_PROFILE_SHOWCASE, value.distinct().take(3).joinToString(",")) }

	val isTrackerEnabled: Boolean
		get() = prefs.getBoolean(KEY_TRACKER_ENABLED, true)

	val isTrackerWifiOnly: Boolean
		get() = prefs.getBoolean(KEY_TRACKER_WIFI_ONLY, false)

	val preferredBranches: String?
		get() = prefs.getString(KEY_PREFERRED_BRANCHES, null)

	val isTrackerChargingOnly: Boolean
		get() = prefs.getBoolean(KEY_TRACKER_CHARGING_ONLY, false)

	val trackerFrequencyFactor: Float
		get() = prefs.getString(KEY_TRACKER_FREQUENCY, null)?.toFloatOrNull() ?: 1f

	val isTrackerNotificationsEnabled: Boolean
		get() = prefs.getBoolean(KEY_TRACKER_NOTIFICATIONS, true)

	val isTrackerNsfwDisabled: Boolean
		get() = prefs.getBoolean(KEY_TRACKER_NO_NSFW, false)

	val trackerDownloadStrategy: TrackerDownloadStrategy
		get() = prefs.getEnumValue(KEY_TRACKER_DOWNLOAD, TrackerDownloadStrategy.DISABLED)

	var notificationSound: Uri
		get() = prefs.getString(KEY_NOTIFICATIONS_SOUND, null)?.toUriOrNull()
			?: Settings.System.DEFAULT_NOTIFICATION_URI
		set(value) = prefs.edit { putString(KEY_NOTIFICATIONS_SOUND, value.toString()) }

	val notificationVibrate: Boolean
		get() = prefs.getBoolean(KEY_NOTIFICATIONS_VIBRATE, false)

	val notificationLight: Boolean
		get() = prefs.getBoolean(KEY_NOTIFICATIONS_LIGHT, true)

	val readerAnimation: ReaderAnimation
		get() = prefs.getEnumValue(KEY_READER_ANIMATION, ReaderAnimation.DEFAULT)

	val readerBackground: ReaderBackground
		get() = prefs.getEnumValue(KEY_READER_BACKGROUND, ReaderBackground.DEFAULT)

	val defaultReaderMode: ReaderMode
		get() = prefs.getEnumValue(KEY_READER_MODE, ReaderMode.STANDARD)

	val isReaderModeDetectionEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_MODE_DETECT, true)

	var isHistoryGroupingEnabled: Boolean
		get() = prefs.getBoolean(KEY_HISTORY_GROUPING, true)
		set(value) = prefs.edit { putBoolean(KEY_HISTORY_GROUPING, value) }

	var isUpdatedGroupingEnabled: Boolean
		get() = prefs.getBoolean(KEY_UPDATED_GROUPING, true)
		set(value) = prefs.edit { putBoolean(KEY_UPDATED_GROUPING, value) }

	var isFeedHeaderVisible: Boolean
		get() = prefs.getBoolean(KEY_FEED_HEADER, true)
		set(value) = prefs.edit { putBoolean(KEY_FEED_HEADER, value) }

	/** «Today» page setup (⋮ → «Настроить «Сегодня»») */
	var isTodayContinueVisible: Boolean
		get() = prefs.getBoolean(KEY_TODAY_CONTINUE, true)
		set(value) = prefs.edit { putBoolean(KEY_TODAY_CONTINUE, value) }

	var isTodayNewChaptersVisible: Boolean
		get() = prefs.getBoolean(KEY_TODAY_NEW_CHAPTERS, true)
		set(value) = prefs.edit { putBoolean(KEY_TODAY_NEW_CHAPTERS, value) }

	var isTodayUpcomingVisible: Boolean
		get() = prefs.getBoolean(KEY_TODAY_UPCOMING, true)
		set(value) = prefs.edit { putBoolean(KEY_TODAY_UPCOMING, value) }

	var isTodayRecentVisible: Boolean
		get() = prefs.getBoolean(KEY_TODAY_RECENT, true)
		set(value) = prefs.edit { putBoolean(KEY_TODAY_RECENT, value) }

	/** How fresh a chapter must be for the Today block, in days; 0 = every unread new chapter */
	var todayNewChaptersDays: Int
		get() = prefs.getInt(KEY_TODAY_NEW_DAYS, 30)
		set(value) = prefs.edit { putInt(KEY_TODAY_NEW_DAYS, value) }

	fun isTodayBlockVisible(block: TodayBlock): Boolean = when (block) {
		TodayBlock.CONTINUE -> isTodayContinueVisible
		TodayBlock.NEW_CHAPTERS -> isTodayNewChaptersVisible
		TodayBlock.UPCOMING -> isTodayUpcomingVisible
		TodayBlock.RECENT -> isTodayRecentVisible
	}

	fun setTodayBlockVisible(block: TodayBlock, isVisible: Boolean) = when (block) {
		TodayBlock.CONTINUE -> isTodayContinueVisible = isVisible
		TodayBlock.NEW_CHAPTERS -> isTodayNewChaptersVisible = isVisible
		TodayBlock.UPCOMING -> isTodayUpcomingVisible = isVisible
		TodayBlock.RECENT -> isTodayRecentVisible = isVisible
	}

	/** Order of the Today blocks, [TodayBlock] keys top to bottom; missing ones go to the end */
	var todayBlocksOrder: List<TodayBlock>
		get() {
			val saved = prefs.getString(KEY_TODAY_ORDER, null)
				?.split(',')
				?.mapNotNull { key -> TodayBlock.entries.find { it.key == key } }
				.orEmpty()
			return (saved + TodayBlock.entries).distinct()
		}
		set(value) = prefs.edit { putString(KEY_TODAY_ORDER, value.joinToString(",") { it.key }) }

	/** «New chapters» list: own list mode and sort order, like the library */
	var updatedListMode: ListMode
		get() = prefs.getEnumValue(KEY_LIST_MODE_UPDATED, ListMode.DETAILED_LIST)
		set(value) = prefs.edit { putEnumValue(KEY_LIST_MODE_UPDATED, value) }

	var updatedSortOrder: ListSortOrder
		get() = prefs.getEnumValue(KEY_UPDATED_ORDER, ListSortOrder.UPDATED)
		set(value) = prefs.edit { putEnumValue(KEY_UPDATED_ORDER, value) }

	val progressIndicatorMode: ProgressIndicatorMode
		get() = prefs.getEnumValue(KEY_PROGRESS_INDICATORS, ProgressIndicatorMode.PERCENT_READ)

	var incognitoModeForNsfw: TriStateOption
		get() = prefs.getEnumValue(KEY_INCOGNITO_NSFW, TriStateOption.ASK)
		set(value) = prefs.edit { putEnumValue(KEY_INCOGNITO_NSFW, value) }

	var isIncognitoModeEnabled: Boolean
		get() = prefs.getBoolean(KEY_INCOGNITO_MODE, false)
		set(value) = prefs.edit { putBoolean(KEY_INCOGNITO_MODE, value) }

	val isReaderMultiTaskEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_MULTITASK, false)

	var isChaptersReverse: Boolean
		get() = prefs.getBoolean(KEY_REVERSE_CHAPTERS, false)
		set(value) = prefs.edit { putBoolean(KEY_REVERSE_CHAPTERS, value) }

	var isChaptersGridView: Boolean
		get() = prefs.getBoolean(KEY_GRID_VIEW_CHAPTERS, false)
		set(value) = prefs.edit { putBoolean(KEY_GRID_VIEW_CHAPTERS, value) }

	val zoomMode: ZoomMode
		get() = prefs.getEnumValue(KEY_ZOOM_MODE, ZoomMode.FIT_CENTER)

	/** Smart updates (Hanten 3.0): titles the new chapters check skips */
	val isTrackSkipFinished: Boolean
		get() = prefs.getBoolean(KEY_TRACK_SKIP_FINISHED, true)

	val isTrackSkipNotStarted: Boolean
		get() = prefs.getBoolean(KEY_TRACK_SKIP_NOT_STARTED, false)

	val isTrackSkipWithNew: Boolean
		get() = prefs.getBoolean(KEY_TRACK_SKIP_WITH_NEW, false)

	val trackSources: Set<String>
		get() = prefs.getStringSet(KEY_TRACK_SOURCES, null) ?: setOf(TRACK_FAVOURITES)

	var appPassword: String?
		get() = prefs.getString(KEY_APP_PASSWORD, null)
		set(value) = prefs.edit {
			if (value != null) putString(KEY_APP_PASSWORD, value) else remove(KEY_APP_PASSWORD)
		}

	var isAppPasswordNumeric: Boolean
		get() = prefs.getBoolean(KEY_APP_PASSWORD_NUMERIC, false)
		set(value) = prefs.edit { putBoolean(KEY_APP_PASSWORD_NUMERIC, value) }

	val searchSuggestionTypes: Set<SearchSuggestionType>
		get() = prefs.getStringSet(KEY_SEARCH_SUGGESTION_TYPES, null)?.let { stringSet ->
			stringSet.mapNotNullTo(EnumSet.noneOf(SearchSuggestionType::class.java)) { x ->
				enumValueOf<SearchSuggestionType>(x)
			}
		} ?: EnumSet.allOf(SearchSuggestionType::class.java)

	var isBiometricProtectionEnabled: Boolean
		get() = prefs.getBoolean(KEY_PROTECT_APP_BIOMETRIC, true)
		set(value) = prefs.edit { putBoolean(KEY_PROTECT_APP_BIOMETRIC, value) }

	val isMirrorSwitchingEnabled: Boolean
		get() = prefs.getBoolean(KEY_MIRROR_SWITCHING, true)

	val isExitConfirmationEnabled: Boolean
		get() = prefs.getBoolean(KEY_EXIT_CONFIRM, false)

	val isDynamicShortcutsEnabled: Boolean
		get() = prefs.getBoolean(KEY_SHORTCUTS, true)

	val isPagesTabEnabled: Boolean
		get() = prefs.getBoolean(KEY_PAGES_TAB, true)

	val defaultDetailsTab: Int
		get() = if (isPagesTabEnabled) {
			val raw = prefs.getString(KEY_DETAILS_TAB, null)?.toIntOrNull() ?: -1
			if (raw == -1) {
				lastDetailsTab
			} else {
				raw
			}.coerceIn(0, 2)
		} else {
			0
		}

	var lastDetailsTab: Int
		get() = prefs.getInt(KEY_DETAILS_LAST_TAB, 0)
		set(value) = prefs.edit { putInt(KEY_DETAILS_LAST_TAB, value) }

	val isContentPrefetchEnabled: Boolean
		get() {
			if (isBackgroundNetworkRestricted()) {
				return false
			}
			val policy =
				NetworkPolicy.from(prefs.getString(KEY_PREFETCH_CONTENT, null), NetworkPolicy.NEVER)
			return policy.isNetworkAllowed(connectivityManager)
		}

	var sourcesSortOrder: SourcesSortOrder
		get() = prefs.getEnumValue(KEY_SOURCES_ORDER, SourcesSortOrder.MANUAL)
		set(value) = prefs.edit { putEnumValue(KEY_SOURCES_ORDER, value) }

	var isSourcesGridMode: Boolean
		get() = prefs.getBoolean(KEY_SOURCES_GRID, false)
		set(value) = prefs.edit { putBoolean(KEY_SOURCES_GRID, value) }

	var sourcesVersion: Int
		get() = prefs.getInt(KEY_SOURCES_VERSION, 0)
		set(value) = prefs.edit { putInt(KEY_SOURCES_VERSION, value) }

	var isAllSourcesEnabled: Boolean
		get() = prefs.getBoolean(KEY_SOURCES_ENABLED_ALL, false)
		set(value) = prefs.edit { putBoolean(KEY_SOURCES_ENABLED_ALL, value) }

	val isPagesNumbersEnabled: Boolean
		get() = prefs.getBoolean(KEY_PAGES_NUMBERS, false)

	val screenshotsPolicy: ScreenshotsPolicy
		get() = prefs.getEnumValue(KEY_SCREENSHOTS_POLICY, ScreenshotsPolicy.ALLOW)

	val isAdBlockEnabled: Boolean
		get() = prefs.getBoolean(KEY_ADBLOCK, false)

	var userSpecifiedMangaDirectories: Set<File>
		get() {
			val set = prefs.getStringSet(KEY_LOCAL_MANGA_DIRS, emptySet()).orEmpty()
			return set.mapNotNullToSet { File(it).takeIfReadable() }
		}
		set(value) {
			val set = value.mapToSet { it.absolutePath }
			prefs.edit { putStringSet(KEY_LOCAL_MANGA_DIRS, set) }
		}

	var userSpecifiedNovelDirectories: Set<File>
		get() {
			val set = prefs.getStringSet(KEY_LOCAL_NOVEL_DIRS, emptySet()).orEmpty()
			return set.mapNotNullToSet { File(it).takeIfReadable() }
		}
		set(value) {
			val set = value.mapToSet { it.absolutePath }
			prefs.edit { putStringSet(KEY_LOCAL_NOVEL_DIRS, set) }
		}

	var mangaStorageDir: File?
		get() = prefs.getString(KEY_LOCAL_STORAGE, null)?.let {
			File(it)
		}?.takeIf { it.exists() && it in userSpecifiedMangaDirectories }
		set(value) = prefs.edit {
			if (value == null) {
				remove(KEY_LOCAL_STORAGE)
			} else {
				val userDirs = userSpecifiedMangaDirectories
				if (value !in userDirs) {
					userSpecifiedMangaDirectories = userDirs + value
				}
				putString(KEY_LOCAL_STORAGE, value.path)
			}
		}

	var allowDownloadOnMeteredNetwork: TriStateOption
		get() = prefs.getEnumValue(KEY_DOWNLOADS_METERED_NETWORK, TriStateOption.ASK)
		set(value) = prefs.edit { putEnumValue(KEY_DOWNLOADS_METERED_NETWORK, value) }

	val preferredDownloadFormat: DownloadFormat
		get() = prefs.getEnumValue(KEY_DOWNLOADS_FORMAT, DownloadFormat.AUTOMATIC)

	var isSuggestionsEnabled: Boolean
		get() = prefs.getBoolean(KEY_SUGGESTIONS, false)
		set(value) = prefs.edit { putBoolean(KEY_SUGGESTIONS, value) }

	val isSuggestionsWiFiOnly: Boolean
		get() = prefs.getBoolean(KEY_SUGGESTIONS_WIFI_ONLY, false)

	val isSuggestionsExcludeNsfw: Boolean
		get() = prefs.getBoolean(KEY_SUGGESTIONS_EXCLUDE_NSFW, false)

	val isSuggestionsIncludeDisabledSources: Boolean
		get() = prefs.getBoolean(KEY_SUGGESTIONS_DISABLED_SOURCES, false)

	val isSuggestionsNotificationAvailable: Boolean
		get() = prefs.getBoolean(KEY_SUGGESTIONS_NOTIFICATIONS, false)

	val suggestionsUpdateIntervalHours: Int
		get() = prefs.getString(KEY_SUGGESTIONS_UPDATE_INTERVAL, null)?.toIntOrNull() ?: 24

	val suggestionsTagsBlacklist: Set<String>
		get() {
			val string = prefs.getString(KEY_SUGGESTIONS_EXCLUDE_TAGS, null)?.trimEnd(' ', ',')
			if (string.isNullOrEmpty()) {
				return emptySet()
			}
			return string.split(',').mapToSet { it.trim() }
		}

	var tagsBlacklist: Set<String>
		get() {
			val string = prefs.getString(KEY_TAGS_BLACKLIST, null)?.trimEnd(' ', ',')
			if (string.isNullOrEmpty()) {
				return emptySet()
			}
			return string.split(',').mapToSet { it.trim() }
		}
		set(value) = prefs.edit { putString(KEY_TAGS_BLACKLIST, value.joinToString(", ")) }

	val isReaderBarEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_BAR, true)

	val isReaderBarTransparent: Boolean
		get() = prefs.getBoolean(KEY_READER_BAR_TRANSPARENT, true)

	val isReaderChapterToastEnabled: Boolean
		get() = prefs.getBoolean(KEY_READER_CHAPTER_TOAST, true)

	val isReaderKeepScreenOn: Boolean
		get() = prefs.getBoolean(KEY_READER_SCREEN_ON, true)

	var readerColorFilter: ReaderColorFilter?
		get() = runCatching {
			ReaderColorFilter(
				brightness = prefs.getFloat(KEY_CF_BRIGHTNESS, ReaderColorFilter.EMPTY.brightness),
				contrast = prefs.getFloat(KEY_CF_CONTRAST, ReaderColorFilter.EMPTY.contrast),
				isInverted = prefs.getBoolean(KEY_CF_INVERTED, ReaderColorFilter.EMPTY.isInverted),
				isGrayscale = prefs.getBoolean(KEY_CF_GRAYSCALE, ReaderColorFilter.EMPTY.isGrayscale),
				isBookBackground = prefs.getBoolean(KEY_CF_BOOK, ReaderColorFilter.EMPTY.isBookBackground),
			).takeUnless { it.isEmpty }
		}.getOrNull()
		set(value) {
			prefs.edit {
				if (value != null) {
					putFloat(KEY_CF_BRIGHTNESS, value.brightness)
					putFloat(KEY_CF_CONTRAST, value.contrast)
					putBoolean(KEY_CF_INVERTED, value.isInverted)
					putBoolean(KEY_CF_GRAYSCALE, value.isGrayscale)
					putBoolean(KEY_CF_BOOK, value.isBookBackground)
				} else {
					remove(KEY_CF_BRIGHTNESS)
					remove(KEY_CF_CONTRAST)
					remove(KEY_CF_INVERTED)
					remove(KEY_CF_GRAYSCALE)
					remove(KEY_CF_BOOK)
				}
			}
		}

	val imagesProxy: Int
		get() {
			val raw = prefs.getString(KEY_IMAGES_PROXY, null)?.toIntOrNull()
			return raw ?: if (prefs.getBoolean(KEY_IMAGES_PROXY_OLD, false)) 0 else -1
		}

	val dnsOverHttps: DoHProvider
		get() = prefs.getEnumValue(KEY_DOH, DoHProvider.NONE)

	var isSSLBypassEnabled: Boolean
		get() = prefs.getBoolean(KEY_SSL_BYPASS, false)
		set(value) = prefs.edit { putBoolean(KEY_SSL_BYPASS, value) }

	val proxyType: Proxy.Type
		get() {
			val raw = prefs.getString(KEY_PROXY_TYPE, null) ?: return Proxy.Type.DIRECT
			return enumValues<Proxy.Type>().find { it.name == raw } ?: Proxy.Type.DIRECT
		}

	val proxyAddress: String?
		get() = prefs.getString(KEY_PROXY_ADDRESS, null)

	val proxyPort: Int
		get() = prefs.getString(KEY_PROXY_PORT, null)?.toIntOrNull() ?: 0

	val proxyLogin: String?
		get() = prefs.getString(KEY_PROXY_LOGIN, null)?.nullIfEmpty()

	val proxyPassword: String?
		get() = prefs.getString(KEY_PROXY_PASSWORD, null)?.nullIfEmpty()

	var localListOrder: SortOrder
		get() = prefs.getEnumValue(KEY_LOCAL_LIST_ORDER, SortOrder.NEWEST)
		set(value) = prefs.edit { putEnumValue(KEY_LOCAL_LIST_ORDER, value) }

	var historySortOrder: ListSortOrder
		get() = prefs.getEnumValue(KEY_HISTORY_ORDER, ListSortOrder.LAST_READ)
		set(value) = prefs.edit { putEnumValue(KEY_HISTORY_ORDER, value) }

	var allFavoritesSortOrder: ListSortOrder
		get() = prefs.getEnumValue(KEY_FAVORITES_ORDER, ListSortOrder.NEWEST)
		set(value) = prefs.edit { putEnumValue(KEY_FAVORITES_ORDER, value) }

	val isWebtoonZoomEnabled: Boolean
		get() = prefs.getBoolean(KEY_WEBTOON_ZOOM, true)

	var isWebtoonGapsEnabled: Boolean
		get() = prefs.getBoolean(KEY_WEBTOON_GAPS, false)
		set(value) = prefs.edit { putBoolean(KEY_WEBTOON_GAPS, value) }

	var isWebtoonPullGestureEnabled: Boolean
		get() = prefs.getBoolean(KEY_WEBTOON_PULL_GESTURE, false)
		set(value) = prefs.edit { putBoolean(KEY_WEBTOON_PULL_GESTURE, value) }

	@get:FloatRange(from = 0.0, to = 0.5)
	val defaultWebtoonZoomOut: Float
		get() = prefs.getInt(KEY_WEBTOON_ZOOM_OUT, 0).coerceIn(0, 50) / 100f

	@get:FloatRange(from = 0.0, to = 1.0)
	var readerAutoscrollSpeed: Float
		get() = prefs.getFloat(KEY_READER_AUTOSCROLL_SPEED, 0f)
		set(@FloatRange(from = 0.0, to = 1.0) value) = prefs.edit {
			putFloat(
				KEY_READER_AUTOSCROLL_SPEED,
				value,
			)
		}

	var isReaderAutoscrollFabVisible: Boolean
		get() = prefs.getBoolean(KEY_READER_AUTOSCROLL_FAB, true)
		set(value) = prefs.edit { putBoolean(KEY_READER_AUTOSCROLL_FAB, value) }

	val isSmartResumeEnabled: Boolean
		get() = prefs.getBoolean(KEY_SMART_RESUME, false)

	val smartResumeCompletionMode: ChapterCompletionMode
		get() = ChapterCompletionMode.from(prefs.getString(KEY_SMART_RESUME_MODE, null))

	val smartResumePercentage: Int
		get() = prefs.getString(KEY_SMART_RESUME_PERCENTAGE, null)?.toIntOrNull()
			?.takeIf { it in 1..100 } ?: 90

	val smartResumePagesRemaining: Int
		get() = prefs.getString(KEY_SMART_RESUME_PAGES, null)?.toIntOrNull()
			?.takeIf { it >= 0 } ?: 1

	val isSmartResumeWaitForUpdates: Boolean
		get() = prefs.getBoolean(KEY_SMART_RESUME_WAIT, false)

	val isPagesPreloadEnabled: Boolean
		get() {
			if (isBackgroundNetworkRestricted()) {
				return false
			}
			val policy = NetworkPolicy.from(
				prefs.getString(KEY_PAGES_PRELOAD, null),
				NetworkPolicy.NON_METERED,
			)
			return policy.isNetworkAllowed(connectivityManager)
		}

	val is32BitColorsEnabled: Boolean
		get() = prefs.getBoolean(KEY_32BIT_COLOR, false)

	val isPeriodicalBackupEnabled: Boolean
		get() = prefs.getBoolean(KEY_BACKUP_PERIODICAL_ENABLED, false)

	val periodicalBackupFrequency: Float
		get() = prefs.getString(KEY_BACKUP_PERIODICAL_FREQUENCY, null)?.toFloatOrNull() ?: 7f

	val periodicalBackupFrequencyMillis: Long
		get() = (TimeUnit.DAYS.toMillis(1) * periodicalBackupFrequency).toLong()

	val periodicalBackupMaxCount: Int
		get() = if (prefs.getBoolean(KEY_BACKUP_PERIODICAL_TRIM, true)) {
			prefs.getInt(KEY_BACKUP_PERIODICAL_COUNT, 10)
		} else {
			Int.MAX_VALUE
		}

	var periodicalBackupDirectory: Uri?
		get() = prefs.getString(KEY_BACKUP_PERIODICAL_OUTPUT, null)?.toUriOrNull()
		set(value) = prefs.edit { putString(KEY_BACKUP_PERIODICAL_OUTPUT, value?.toString()) }

	val isBackupTelegramUploadEnabled: Boolean
		get() = prefs.getBoolean(KEY_BACKUP_TG_ENABLED, false)

	var backupTelegramChatId: String?
		get() = prefs.getString(KEY_BACKUP_TG_CHAT, null)?.nullIfEmpty()
		set(value) = prefs.edit { putString(KEY_BACKUP_TG_CHAT, value) }

	val backupTelegramToken: String?
		get() = prefs.getString(KEY_BACKUP_TG_TOKEN, null)?.nullIfEmpty()

	var backupTelegramBotName: String?
		get() = prefs.getString(KEY_BACKUP_TG_BOT_NAME, null)?.nullIfEmpty()
		set(value) = prefs.edit { putString(KEY_BACKUP_TG_BOT_NAME, value) }

	val isReadingTimeEstimationEnabled: Boolean
		get() = prefs.getBoolean(KEY_READING_TIME, true)

	val isPagesSavingAskEnabled: Boolean
		get() = prefs.getBoolean(KEY_PAGES_SAVE_ASK, true)

	val isStatsEnabled: Boolean
		get() = prefs.getBoolean(KEY_STATS_ENABLED, false)

	/**
	 * The Services switch writes only [KEY_ERROR_REPORTS], so once that key exists it alone decides
	 * (before, an old "crash analytics" key kept reports on after the switch was turned off).
	 */
	var isErrorReportsEnabled: Boolean
		get() = if (prefs.contains(KEY_ERROR_REPORTS)) {
			prefs.getBoolean(KEY_ERROR_REPORTS, false)
		} else {
			prefs.getBoolean(KEY_CRASH_ANALYTICS_ENABLED, false) || prefs.getBoolean(KEY_SOURCE_ERROR_REPORTS, false)
		}
		set(value) {
			prefs.edit {
				putBoolean(KEY_ERROR_REPORTS, value)
				putBoolean(KEY_CRASH_ANALYTICS_ENABLED, value)
				putBoolean(KEY_SOURCE_ERROR_REPORTS, value)
			}
		}

	var isCrashAnalyticsEnabled: Boolean
		get() = isErrorReportsEnabled
		set(value) = prefs.edit { putBoolean(KEY_CRASH_ANALYTICS_ENABLED, value) }

	var isSourceErrorReportsEnabled: Boolean
		get() = isErrorReportsEnabled
		set(value) = prefs.edit { putBoolean(KEY_SOURCE_ERROR_REPORTS, value) }

	var gitHubMirror: GitHubMirror
		get() = prefs.getEnumValue(KEY_GITHUB_MIRROR, GitHubMirror.KEIYOUSHI)
		set(value) = prefs.edit { putEnumValue(KEY_GITHUB_MIRROR, value) }

	val isAutoLocalChaptersCleanupEnabled: Boolean
		get() = prefs.getBoolean(KEY_CHAPTERS_CLEAR_AUTO, false)

	var downloadOffPeakStart: String
		get() = prefs.getString(KEY_DOWNLOAD_OFF_PEAK_START, "00:00") ?: "00:00"
		set(value) = prefs.edit { putString(KEY_DOWNLOAD_OFF_PEAK_START, value) }

	var downloadOffPeakEnd: String
		get() = prefs.getString(KEY_DOWNLOAD_OFF_PEAK_END, "06:00") ?: "06:00"
		set(value) = prefs.edit { putString(KEY_DOWNLOAD_OFF_PEAK_END, value) }

	var isDownloadOffPeakEnabled: Boolean
		get() = prefs.getBoolean(KEY_DOWNLOAD_OFF_PEAK_ENABLED, false)
		set(value) = prefs.edit { putBoolean(KEY_DOWNLOAD_OFF_PEAK_ENABLED, value) }

	var downloadStorageQuota: Long
		get() = prefs.getString(KEY_DOWNLOAD_STORAGE_QUOTA, null)?.toLongOrNull() ?: 0L
		set(value) = prefs.edit { putString(KEY_DOWNLOAD_STORAGE_QUOTA, value.toString()) }

	var isAutoDownloadNextChapterEnabled: Boolean
		get() = prefs.getBoolean(KEY_AUTO_DOWNLOAD_NEXT, false)
		set(value) = prefs.edit { putBoolean(KEY_AUTO_DOWNLOAD_NEXT, value) }

	var isDownloadOnlyOnChargingEnabled: Boolean
		get() = prefs.getBoolean(KEY_DOWNLOAD_ONLY_ON_CHARGING, false)
		set(value) = prefs.edit { putBoolean(KEY_DOWNLOAD_ONLY_ON_CHARGING, value) }

	var downloadBandwidthLimit: Int
		get() = prefs.getInt(KEY_DOWNLOAD_BANDWIDTH_LIMIT, 0) // in KB/s, 0 = unlimited
		set(value) = prefs.edit { putInt(KEY_DOWNLOAD_BANDWIDTH_LIMIT, value) }

	fun isPagesCropEnabled(mode: ReaderMode): Boolean {
		val rawValue = prefs.getStringSet(KEY_READER_CROP, emptySet())
		if (rawValue.isNullOrEmpty()) {
			return false
		}
		val needle = if (mode == ReaderMode.WEBTOON) READER_CROP_WEBTOON else READER_CROP_PAGED
		return needle.toString() in rawValue
	}

	fun isTipEnabled(tip: String): Boolean {
		return prefs.getStringSet(KEY_TIPS_CLOSED, emptySet())?.contains(tip) != true
	}

	fun closeTip(tip: String) {
		val closedTips = prefs.getStringSet(KEY_TIPS_CLOSED, emptySet()).orEmpty()
		if (tip in closedTips) {
			return
		}
		prefs.edit { putStringSet(KEY_TIPS_CLOSED, closedTips + tip) }
	}

	fun isIncognitoModeEnabled(isNsfw: Boolean): Boolean {
		return isIncognitoModeEnabled || (isNsfw && incognitoModeForNsfw == TriStateOption.ENABLED)
	}

	fun getPagesSaveDir(context: Context): DocumentFile? =
		prefs.getString(KEY_PAGES_SAVE_DIR, null)?.toUriOrNull()?.let {
			DocumentFile.fromTreeUri(context, it)?.takeIf { it.canWrite() }
		}

	fun setPagesSaveDir(uri: Uri?) {
		prefs.edit { putString(KEY_PAGES_SAVE_DIR, uri?.toString()) }
	}

	fun getMangaListBadges(): Int {
		val raw = prefs.getStringSet(KEY_MANGA_LIST_BADGES, mangaListBadgesDefault).orEmpty()
		var result = 0
		for (item in raw) {
			result = result or item.toInt()
		}
		return result
	}

	fun subscribe(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
		prefs.registerOnSharedPreferenceChangeListener(listener)
	}

	fun unsubscribe(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
		prefs.unregisterOnSharedPreferenceChangeListener(listener)
	}

	fun observeChanges() = prefs.observeChanges()

	fun observe(vararg keys: String): Flow<String?> = prefs.observeChanges()
		.filter { key -> key == null || key in keys }
		.onStart { emit(null) }
		.flowOn(Dispatchers.IO)

	fun getAllValues(): Map<String, *> = prefs.all

    fun upsertAll(m: Map<String, *>, isMerge: Boolean = false) {
		// A backup is JSON: 17.0f comes back as Int 17 and 1.6 as Double (which putAll used to drop).
		// Keep the type the app already uses for the key, so readers don't crash on getFloat/getInt.
		val known = prefs.all
		// Folder links (content://…) only work on the device that granted them: keep this device's own value
		val grantedUris = context.contentResolver.persistedUriPermissions.mapTo(HashSet()) { it.uri.toString() }
		val fixed = m.filter { (_, value) ->
			value !is String || !value.startsWith("content://") || value in grantedUris
		}.mapValues { (key, value) -> coerceBackupValue(value, known[key]) }
		val kept = known.filter { (key, value) ->
			key !in fixed && value is String && value.startsWith("content://")
		}
		prefs.edit {
			if (!isMerge) {
				clear()
			}
			putAll(kept)
			putAll(fixed)
		}
	}

	private fun coerceBackupValue(value: Any?, current: Any?): Any? = when {
		value !is Number -> value
		current is Float -> value.toFloat()
		current is Int -> value.toInt()
		current is Long -> value.toLong()
		current is String -> value.toString()
		value is Double -> value.toFloat()
		else -> value
	}

	private fun isBackgroundNetworkRestricted(): Boolean {
		return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
			connectivityManager.restrictBackgroundStatus == ConnectivityManager.RESTRICT_BACKGROUND_STATUS_ENABLED
		} else {
			false
		}
	}

	companion object {

		const val TRACK_HISTORY = "history"
		const val TRACK_FAVOURITES = "favourites"

		const val KEY_ADBLOCK = "adblock"
		const val KEY_LIST_MODE = "list_mode_2"
		const val KEY_LIST_MODE_HISTORY = "list_mode_history"
		const val KEY_LIST_MODE_FAVORITES = "list_mode_favorites"
		const val KEY_LIST_MODE_SUGGESTIONS = "list_mode_suggestions"
		const val KEY_THEME = "theme"
		const val KEY_COLOR_THEME = "color_theme"
		const val KEY_THEME_AMOLED = "amoled_theme"
		const val KEY_ACCENT_COLOR = "accent_color"
		const val KEY_ANIMATIONS = "hanten_animations"
		const val KEY_EASTER_EGGS = "hanten_easter_eggs"
		const val KEY_RETRO_UNLOCKED = "hanten_retro_unlocked"
		const val KEY_THEME_BEFORE_RETRO = "hanten_theme_before_retro"
		const val KEY_CORNER_STYLE = "corner_style"
		const val KEY_OFFLINE_DISABLED = "no_offline"
		const val KEY_PAGES_CACHE_CLEAR = "pages_cache_clear"
		const val KEY_HTTP_CACHE_CLEAR = "http_cache_clear"
		const val KEY_COOKIES_CLEAR = "cookies_clear"
		const val KEY_CHAPTERS_CLEAR = "chapters_clear"
		const val KEY_CHAPTERS_CLEAR_AUTO = "chapters_clear_auto"
		const val KEY_THUMBS_CACHE_CLEAR = "thumbs_cache_clear"
		const val KEY_SEARCH_HISTORY_CLEAR = "search_history_clear"
		const val KEY_UPDATES_FEED_CLEAR = "updates_feed_clear"
		const val KEY_GRID_SIZE = "grid_size"
		const val KEY_GRID_SIZE_PAGES = "grid_size_pages"
		const val KEY_REMOTE_SOURCES = "remote_sources"
		const val KEY_LOCAL_STORAGE = "local_storage"
		const val KEY_READER_DOUBLE_PAGES = "reader_double_pages"
		const val KEY_READER_DOUBLE_PAGES_SENSITIVITY = "reader_double_pages_sensitivity_2"
		const val KEY_READER_DOUBLE_FOLDABLE = "reader_double_foldable"
		const val KEY_READER_ZOOM_BUTTONS = "reader_zoom_buttons"
		const val KEY_READER_CONTROL_LTR = "reader_taps_ltr"
		const val KEY_READER_NAVIGATION_INVERTED = "reader_navigation_inverted"
		const val KEY_READER_FULLSCREEN = "reader_fullscreen"
		const val KEY_READER_VOLUME_BUTTONS = "reader_volume_buttons"
		const val KEY_READER_ORIENTATION = "reader_orientation"
		const val KEY_TRACKER_ENABLED = "tracker_enabled"
		const val KEY_TRACKER_WIFI_ONLY = "tracker_wifi"
		const val KEY_TRACKER_CHARGING_ONLY = "tracker_charging"
		const val KEY_PREFERRED_BRANCHES = "preferred_branches"
		const val KEY_TRACKER_FREQUENCY = "tracker_freq"
		const val KEY_TRACK_SOURCES = "track_sources"
		const val KEY_TRACK_SKIP_FINISHED = "track_skip_finished"
		const val KEY_TRACK_SKIP_NOT_STARTED = "track_skip_not_started"
		const val KEY_TRACK_SKIP_WITH_NEW = "track_skip_with_new"
		const val KEY_TRACK_CATEGORIES = "track_categories"
		const val KEY_TRACK_WARNING = "track_warning"
		const val KEY_TRACKER_NOTIFICATIONS = "tracker_notifications"
		const val KEY_TRACKER_NO_NSFW = "tracker_no_nsfw"
		const val KEY_TRACKER_DOWNLOAD = "tracker_download"
		const val KEY_NOTIFICATIONS_SETTINGS = "notifications_settings"
		const val KEY_NOTIFICATIONS_SOUND = "notifications_sound"
		const val KEY_NOTIFICATIONS_VIBRATE = "notifications_vibrate"
		const val KEY_NOTIFICATIONS_LIGHT = "notifications_light"
		const val KEY_NOTIFICATIONS_INFO = "tracker_notifications_info"
		const val KEY_READER_ANIMATION = "reader_animation2"
		const val KEY_READER_CONTROLS = "reader_controls"
		const val KEY_READER_MODE = "reader_mode"
		const val KEY_READER_MODE_DETECT = "reader_mode_detect"
		const val KEY_READER_CROP = "reader_crop"
		const val KEY_APP_PASSWORD = "app_password"
		const val KEY_APP_PASSWORD_NUMERIC = "app_password_num"
		const val KEY_PROTECT_APP = "protect_app"
		const val KEY_PROTECT_APP_BIOMETRIC = "protect_app_bio"
		const val KEY_ZOOM_MODE = "zoom_mode"
		const val KEY_BACKUP = "backup"
		const val KEY_RESTORE = "restore"
		const val KEY_BACKUP_PERIODICAL_ENABLED = "backup_periodic"
		const val KEY_BACKUP_PERIODICAL_FREQUENCY = "backup_periodic_freq"
		const val KEY_BACKUP_PERIODICAL_TRIM = "backup_periodic_trim"
		const val KEY_BACKUP_PERIODICAL_COUNT = "backup_periodic_count"
		const val KEY_BACKUP_PERIODICAL_OUTPUT = "backup_periodic_output"
		const val KEY_BACKUP_PERIODICAL_LAST = "backup_periodic_last"
		const val KEY_HISTORY_GROUPING = "history_grouping"
		const val KEY_UPDATED_GROUPING = "updated_grouping"
		const val KEY_PROGRESS_INDICATORS = "progress_indicators"
		const val KEY_REVERSE_CHAPTERS = "reverse_chapters"
		const val KEY_GRID_VIEW_CHAPTERS = "grid_view_chapters"
		const val KEY_INCOGNITO_NSFW = "incognito_nsfw"
		const val KEY_PAGES_NUMBERS = "pages_numbers"
		const val KEY_SCREENSHOTS_POLICY = "screenshots_policy"
		const val KEY_PAGES_PRELOAD = "pages_preload"
		const val KEY_SMART_RESUME = "reader_smart_resume"
		const val KEY_SMART_RESUME_MODE = "reader_smart_resume_mode"
		const val KEY_SMART_RESUME_PERCENTAGE = "reader_smart_resume_percentage"
		const val KEY_SMART_RESUME_PAGES = "reader_smart_resume_pages"
		const val KEY_SMART_RESUME_WAIT = "reader_smart_resume_wait"
		const val KEY_SUGGESTIONS = "suggestions"
		const val KEY_SUGGESTIONS_WIFI_ONLY = "suggestions_wifi"
		const val KEY_SUGGESTIONS_EXCLUDE_NSFW = "suggestions_exclude_nsfw"
		const val KEY_SUGGESTIONS_EXCLUDE_TAGS = "suggestions_exclude_tags"
		const val KEY_TAGS_BLACKLIST = "tags_blacklist"
		const val KEY_SUGGESTIONS_DISABLED_SOURCES = "suggestions_disabled_sources"
		const val KEY_SUGGESTIONS_NOTIFICATIONS = "suggestions_notifications"
		const val KEY_SUGGESTIONS_UPDATE_INTERVAL = "suggestions_update_interval"
		const val KEY_SHIKIMORI = "shikimori"
		const val KEY_ANILIST = "anilist"
		const val KEY_MAL = "mal"
		const val KEY_DOWNLOADS_METERED_NETWORK = "downloads_metered_network"
		const val KEY_DOWNLOADS_FORMAT = "downloads_format"
		const val KEY_ALL_FAVOURITES_VISIBLE = "all_favourites_visible"
		const val KEY_LIBRARY_FOLDERS_MODE = "library_folders_mode"
		const val KEY_PROFILE_NAME = "profile_name"
		const val KEY_PROFILE_AVATAR = "profile_avatar"
		const val KEY_PROFILE_COLOR = "profile_color"
		const val KEY_PROFILE_SHOWCASE = "profile_showcase"
		const val KEY_DOH = "doh"
		const val KEY_EXIT_CONFIRM = "exit_confirm"
		const val KEY_INCOGNITO_MODE = "incognito"
		const val KEY_READER_MULTITASK = "reader_multitask"
		const val KEY_SYNC = "sync"
		const val KEY_SYNC_SETTINGS = "sync_settings"
		const val KEY_READER_BAR = "reader_bar"
		const val KEY_READER_BAR_TRANSPARENT = "reader_bar_transparent"
		const val KEY_READER_CHAPTER_TOAST = "reader_chapter_toast"
		const val KEY_READER_BACKGROUND = "reader_background"
		const val KEY_READER_SCREEN_ON = "reader_screen_on"
		const val KEY_SHORTCUTS = "dynamic_shortcuts"
		const val KEY_READER_TAP_ACTIONS = "reader_tap_actions"
		const val KEY_READER_OPTIMIZE = "reader_optimize"
		const val KEY_LOCAL_LIST_ORDER = "local_order"
		const val KEY_HISTORY_ORDER = "history_order"
		const val KEY_FAVORITES_ORDER = "fav_order"
		const val KEY_WEBTOON_GAPS = "webtoon_gaps"
		const val KEY_WEBTOON_ZOOM = "webtoon_zoom"
		const val KEY_WEBTOON_ZOOM_OUT = "webtoon_zoom_out"
		const val KEY_WEBTOON_PULL_GESTURE = "webtoon_pull_gesture"
		const val KEY_PREFETCH_CONTENT = "prefetch_content"
		const val KEY_APP_LOCALE = "app_locale"
		const val KEY_SOURCES_GRID = "sources_grid"
		const val KEY_TIPS_CLOSED = "tips_closed"
		const val KEY_SSL_BYPASS = "ssl_bypass"
		const val KEY_READER_AUTOSCROLL_SPEED = "as_speed"
		const val KEY_READER_AUTOSCROLL_FAB = "as_fab"
		const val KEY_MIRROR_SWITCHING = "mirror_switching"
		const val KEY_PROXY = "proxy"
		const val KEY_PROXY_TYPE = "proxy_type_2"
		const val KEY_PROXY_ADDRESS = "proxy_address"
		const val KEY_PROXY_PORT = "proxy_port"
		const val KEY_PROXY_AUTH = "proxy_auth"
		const val KEY_PROXY_LOGIN = "proxy_login"
		const val KEY_PROXY_PASSWORD = "proxy_password"
		const val KEY_IMAGES_PROXY = "images_proxy_2"
		const val KEY_LOCAL_MANGA_DIRS = "local_manga_dirs"
		const val KEY_LOCAL_NOVEL_DIRS = "local_novel_dirs"
		const val KEY_DISABLE_NSFW = "no_nsfw"
			const val KEY_NAV_MAIN = "nav_main"
			private const val NAV_MAX_ITEMS = 6 // MainNavigationDelegate.MAX_ITEM_COUNT
		const val KEY_NAV_LABELS = "nav_labels"
		const val KEY_NAV_PINNED = "nav_pinned"
		const val KEY_MAIN_FAB = "main_fab"
		const val KEY_32BIT_COLOR = "enhanced_colors"
		const val KEY_SOURCES_ORDER = "sources_sort_order"
		const val KEY_SOURCES_CATALOG = "sources_catalog"
		const val KEY_EXTENSION_DOWNLOADER = "extension_downloader"
		const val KEY_CF_BRIGHTNESS = "cf_brightness"
		const val KEY_CF_CONTRAST = "cf_contrast"
		const val KEY_CF_INVERTED = "cf_inverted"
		const val KEY_CF_GRAYSCALE = "cf_grayscale"
		const val KEY_CF_BOOK = "cf_book"
		const val KEY_PAGES_TAB = "pages_tab"
		const val KEY_DETAILS_TAB = "details_tab"
		const val KEY_DETAILS_LAST_TAB = "details_last_tab"
		const val KEY_READING_TIME = "reading_time"
		const val KEY_PAGES_SAVE_DIR = "pages_dir"
		const val KEY_PAGES_SAVE_ASK = "pages_dir_ask"
		const val KEY_STATS_ENABLED = "stats_on"
		const val KEY_FEED_HEADER = "feed_header"
		const val KEY_TODAY_CONTINUE = "today_continue"
		const val KEY_TODAY_NEW_CHAPTERS = "today_new_chapters"
		const val KEY_TODAY_UPCOMING = "today_upcoming"
		const val KEY_TODAY_RECENT = "today_recent"
		const val KEY_TODAY_NEW_DAYS = "today_new_days"
		const val KEY_TODAY_ORDER = "today_order"
		const val KEY_LIST_MODE_UPDATED = "list_mode_updated"
		const val KEY_UPDATED_ORDER = "updated_order"
		const val KEY_SEARCH_SUGGESTION_TYPES = "search_suggest_types"
		const val KEY_SOURCES_VERSION = "sources_version"
		const val KEY_SOURCES_ENABLED_ALL = "sources_enabled_all"
		const val KEY_QUICK_FILTER = "quick_filter"
		const val KEY_COLLAPSE_DESCRIPTION = "description_collapse"
		const val KEY_BACKUP_TG_ENABLED = "backup_periodic_tg_enabled"
		const val KEY_BACKUP_TG_CHAT = "backup_periodic_tg_chat_id"
		const val KEY_BACKUP_TG_TOKEN = "backup_periodic_tg_token"
		const val KEY_BACKUP_TG_BOT_NAME = "backup_periodic_tg_bot_name"
		const val KEY_MANGA_LIST_BADGES = "manga_list_badges"
		const val KEY_CRASH_ANALYTICS_ENABLED = "crash_analytics_enabled"
		const val KEY_SOURCE_ERROR_REPORTS = "source_error_reports"
		const val KEY_ERROR_REPORTS = "error_reports"
		const val KEY_GITHUB_MIRROR = "github_mirror"

		const val KEY_DOWNLOAD_OFF_PEAK_START = "download_off_peak_start"
		const val KEY_DOWNLOAD_OFF_PEAK_END = "download_off_peak_end"
		const val KEY_DOWNLOAD_OFF_PEAK_ENABLED = "download_off_peak_enabled"
		const val KEY_DOWNLOAD_STORAGE_QUOTA = "download_storage_quota"
		const val KEY_AUTO_DOWNLOAD_NEXT = "auto_download_next"
		const val KEY_DOWNLOAD_BANDWIDTH_LIMIT = "download_bandwidth_limit"
		const val KEY_DOWNLOAD_ONLY_ON_CHARGING = "download_only_on_charging"

		// keys for non-persistent preferences
		const val KEY_APP_VERSION = "app_version"
		const val KEY_IGNORE_DOZE = "ignore_dose"
		const val KEY_TRACKER_DEBUG = "tracker_debug"
		const val KEY_LINK_WEBLATE = "about_app_translation"
		const val KEY_LINK_TELEGRAM = "about_telegram"
		const val KEY_LINK_GITHUB = "about_github"
		const val KEY_LINK_WEBSITE = "about_website"
		const val KEY_LINK_MANUAL = "about_help"
		const val KEY_PROXY_TEST = "proxy_test"
		const val KEY_OPEN_BROWSER = "open_browser"
		const val KEY_HANDLE_LINKS = "handle_links"
		const val KEY_BACKUP_TG = "backup_periodic_tg"
		const val KEY_BACKUP_TG_OPEN = "backup_periodic_tg_open"
		const val KEY_BACKUP_TG_TEST = "backup_periodic_tg_test"
		const val KEY_CLEAR_MANGA_DATA = "manga_data_clear"
		const val KEY_STORAGE_USAGE = "storage_usage"
		const val KEY_WEBVIEW_CLEAR = "webview_clear"

		// old keys are for migration only
		private const val KEY_IMAGES_PROXY_OLD = "images_proxy"

		// values
		private const val READER_CROP_PAGED = 1
		private const val READER_CROP_WEBTOON = 2
	}
}
