package com.nothinglauncher.core

import java.util.Calendar

/**
 * Shared ISO 8601 week-number helper so every clock/calendar surface reports consistent `W<nn>`.
 */
object DateWeekUtils {

    fun isoWeekNumber(source: Calendar): Int {
        val iso = Calendar.getInstance(source.timeZone).apply {
            firstDayOfWeek = Calendar.MONDAY
            minimalDaysInFirstWeek = 4
            timeInMillis = source.timeInMillis
        }
        return iso.get(Calendar.WEEK_OF_YEAR)
    }
}
