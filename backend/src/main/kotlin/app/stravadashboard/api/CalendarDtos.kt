package app.stravadashboard.api

import app.stravadashboard.domain.calendar.CalendarDay
import app.stravadashboard.domain.calendar.CalendarRun
import app.stravadashboard.domain.calendar.CalendarWeek
import app.stravadashboard.domain.calendar.TrainingCalendar
import app.stravadashboard.domain.calendar.WeekTotals
import app.stravadashboard.domain.model.roundHalfUpToInt
import app.stravadashboard.domain.model.roundOneDecimal
import app.stravadashboard.domain.model.toKmOneDecimal
import kotlinx.serialization.Serializable

// No default values: every field, null or not, is always in the JSON (031 spec, GET /api/calendar).

@Serializable
data class CalendarResponse(
    val hasOlder: Boolean,
    val weeks: List<CalendarWeekDto>,
)

@Serializable
data class CalendarWeekDto(
    val weekStart: String,
    val weekEnd: String,
    val kind: String,
    val totals: WeekTotalsDto?,
    val days: List<CalendarDayDto>,
)

@Serializable
data class WeekTotalsDto(
    val movingTimeSeconds: Int,
    val distanceKm: Double,
    val load: Double?,
    val elevationGainMeters: Int?,
    val fitness: Double?,
    val fatigue: Double?,
    val form: Double?,
    val rampPercent: Int?,
    val rampWarning: Boolean,
    val zoneMix: String?,
)

@Serializable
data class CalendarDayDto(
    val date: String,
    val isToday: Boolean,
    val runs: List<CalendarRunDto>,
)

@Serializable
data class CalendarRunDto(
    val id: Long,
    val name: String,
    val movingTimeSeconds: Int?,
    val distanceKm: Double,
    val averageHeartRateBpm: Int?,
    val paceSecondsPerKm: Int?,
    val gapSecondsPerKm: Int?,
    val load: Double?,
    val zoneSeconds: ZoneSecondsDto?,
)

@Serializable
data class ZoneSecondsDto(
    val easy: Int,
    val subt: Int,
    val hard: Int,
)

internal const val DAYS_TO_SUNDAY = 6L

fun TrainingCalendar.toDto(): CalendarResponse = CalendarResponse(hasOlder, weeks.map { it.toDto() })

private fun CalendarWeek.toDto(): CalendarWeekDto =
    CalendarWeekDto(
        weekStart = weekStart.toString(),
        weekEnd = weekStart.plusDays(DAYS_TO_SUNDAY).toString(),
        kind = kind.name.lowercase(),
        totals = totals?.toDto(),
        days = days.map { it.toDto() },
    )

private fun WeekTotals.toDto(): WeekTotalsDto {
    val fitness = fitness
    val fatigue = fatigue
    return WeekTotalsDto(
        movingTimeSeconds = movingTime.value,
        distanceKm = distance.toKmOneDecimal(),
        load = load?.let(::roundOneDecimal),
        elevationGainMeters = elevationGain?.let { roundHalfUpToInt(it.value) },
        fitness = fitness?.let(::roundOneDecimal),
        fatigue = fatigue?.let(::roundOneDecimal),
        // Rounded from the unrounded difference, as 005 does.
        form = if (fitness != null && fatigue != null) roundOneDecimal(fitness - fatigue) else null,
        rampPercent = rampPercent,
        rampWarning = rampWarning,
        zoneMix = zoneMix?.label,
    )
}

private fun CalendarDay.toDto(): CalendarDayDto = CalendarDayDto(date.toString(), isToday, runs.map { it.toDto() })

private fun CalendarRun.toDto(): CalendarRunDto =
    CalendarRunDto(
        id = run.id.value,
        name = run.name,
        movingTimeSeconds = run.movingTime?.value?.takeIf { it > 0 },
        distanceKm = run.distance.toKmOneDecimal(),
        averageHeartRateBpm = run.averageHeartRateBpm?.takeIf { it > 0 }?.let(::roundHalfUpToInt),
        paceSecondsPerKm = pace?.value,
        gapSecondsPerKm = gap?.value,
        load = load?.let(::roundOneDecimal),
        zoneSeconds = zoneTime?.let { ZoneSecondsDto(it.easy, it.subt, it.hard) },
    )
