package hanten.wre.app.core.prefs

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import hanten.wre.app.R

/** Blocks of the «Today» page the user can hide and reorder (⋮ → «Настроить «Сегодня»») */
enum class TodayBlock(
	val key: String,
	@StringRes val titleResId: Int,
	@DrawableRes val iconResId: Int,
) {

	CONTINUE("continue", R.string.today_config_continue, R.drawable.ic_play),
	NEW_CHAPTERS("new", R.string.new_chapters, R.drawable.ic_updated),
	UPCOMING("upcoming", R.string.upcoming_title, R.drawable.ic_feed),
	RECENT("recent", R.string.today_recent, R.drawable.ic_history),
}
