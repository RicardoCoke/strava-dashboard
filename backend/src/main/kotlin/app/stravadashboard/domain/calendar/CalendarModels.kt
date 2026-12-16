package app.stravadashboard.domain.calendar

import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SecondsPerKm
import java.time.LocalDate

/** Seconds in each of 005's three HR zones. */
data class ZoneTime(
    val easy: Int,
    val subt: Int,
    val hard: Int,
) {
    val total: Int get() = easy + subt + hard

    operator fun plus(other: ZoneTime): ZoneTime = ZoneTime(easy + other.easy, subt + other.subt, hard + other.hard)
}

enum class ZoneMix(
    val label: String,
) {
    BASE("Base"),
    POLARIZED("Polarized"),
    PYRAMID("Pyramid"),
    THRESHOLD("Threshold"),
    ;

    companion object {
        private const val BASE_EASY_TENTHS = 9
        private const val TENTHS = 10
        private const val THRESHOLD_SUBT_QUARTERS = 1
        private const val QUARTERS = 4

        /** 031 R8, checked in order: Base ≥ 90 % easy, Polarized hard > subT, Threshold subT ≥ 25 %, else Pyramid. */
        fun of(time: ZoneTime): ZoneMix? =
            when {
                time.total == 0 -> null
                TENTHS * time.easy >= BASE_EASY_TENTHS * time.total -> BASE
                time.hard > time.subt -> POLARIZED
                QUARTERS * time.subt >= THRESHOLD_SUBT_QUARTERS * time.total -> THRESHOLD
                else -> PYRAMID
            }
    }
}

/**
 * [zoneTime] is in the load formula's three zones, for the week's [ZoneMix]; [zoneSeconds] in the seven the page shows
 * (035). Both and [load] are null when the run doesn't count for 005 or no LTHR is set.
 */
data class CalendarRun(
    val run: RunActivity,
    val pace: SecondsPerKm?,
    val gap: SecondsPerKm?,
    val load: Double?,
    val zoneTime: ZoneTime?,
    val zoneSeconds: List<Int>?,
)

data class CalendarDay(
    val date: LocalDate,
    val isToday: Boolean,
    val runs: List<CalendarRun>,
)

/** Unrounded; form is fitness − fatigue, rounded in the mapper. Load-based values are null without an LTHR. */
data class WeekTotals(
    val movingTime: Seconds,
    val distance: Meters,
    val load: Double?,
    val elevationGain: Meters?,
    val fitness: Double?,
    val fatigue: Double?,
    val rampPercent: Int?,
    val rampWarning: Boolean,
    val zoneMix: ZoneMix?,
)

enum class WeekKind { NEXT, CURRENT, PAST }

/** [totals] is null only for next week. */
data class CalendarWeek(
    val weekStart: LocalDate,
    val kind: WeekKind,
    val totals: WeekTotals?,
    val days: List<CalendarDay>,
)

data class TrainingCalendar(
    val weeks: List<CalendarWeek>,
    val hasOlder: Boolean,
)
