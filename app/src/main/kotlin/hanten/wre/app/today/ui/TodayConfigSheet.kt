package hanten.wre.app.today.ui

import android.content.Context
import android.view.LayoutInflater
import com.google.android.material.bottomsheet.BottomSheetDialog
import hanten.wre.app.R
import hanten.wre.app.core.prefs.AppSettings
import hanten.wre.app.databinding.SheetTodayConfigBinding

/**
 * ⋮ → «Настроить «Сегодня»»: which blocks the page shows and how fresh «New chapters» must be.
 * Every change is saved at once; [onChanged] redraws the page.
 */
object TodayConfigSheet {

	fun show(context: Context, settings: AppSettings, onChanged: () -> Unit) {
		val dialog = BottomSheetDialog(context)
		val binding = SheetTodayConfigBinding.inflate(LayoutInflater.from(dialog.context))
		binding.switchContinue.isChecked = settings.isTodayContinueVisible
		binding.switchNewChapters.isChecked = settings.isTodayNewChaptersVisible
		binding.switchUpcoming.isChecked = settings.isTodayUpcomingVisible
		binding.switchRecent.isChecked = settings.isTodayRecentVisible
		binding.groupPeriod.check(
			when (settings.todayNewChaptersDays) {
				7 -> R.id.button_period_7
				0 -> R.id.button_period_all
				else -> R.id.button_period_30
			},
		)
		binding.switchContinue.setOnCheckedChangeListener { _, checked ->
			settings.isTodayContinueVisible = checked
			onChanged()
		}
		binding.switchNewChapters.setOnCheckedChangeListener { _, checked ->
			settings.isTodayNewChaptersVisible = checked
			onChanged()
		}
		binding.switchUpcoming.setOnCheckedChangeListener { _, checked ->
			settings.isTodayUpcomingVisible = checked
			onChanged()
		}
		binding.switchRecent.setOnCheckedChangeListener { _, checked ->
			settings.isTodayRecentVisible = checked
			onChanged()
		}
		binding.groupPeriod.addOnButtonCheckedListener { _, checkedId, isChecked ->
			if (!isChecked) return@addOnButtonCheckedListener
			settings.todayNewChaptersDays = when (checkedId) {
				R.id.button_period_7 -> 7
				R.id.button_period_all -> 0
				else -> 30
			}
			onChanged()
		}
		dialog.setContentView(binding.root)
		dialog.show()
	}
}
