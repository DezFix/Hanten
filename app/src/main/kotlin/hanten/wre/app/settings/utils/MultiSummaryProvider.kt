package hanten.wre.app.settings.utils

import androidx.annotation.StringRes
import androidx.preference.MultiSelectListPreference
import androidx.preference.Preference

class MultiSummaryProvider(@StringRes private val emptySummaryId: Int) :
	Preference.SummaryProvider<MultiSelectListPreference> {

	override fun provideSummary(preference: MultiSelectListPreference): CharSequence {
		// Saved values may contain options that no longer exist
		val titles = preference.values.mapNotNull { preference.entries.getOrNull(preference.findIndexOfValue(it)) }
		return if (titles.isEmpty()) {
			preference.context.getString(emptySummaryId)
		} else {
			titles.joinToString(", ")
		}
	}
}
