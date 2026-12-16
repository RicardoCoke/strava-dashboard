package app.stravadashboard.domain.calendar

import app.stravadashboard.domain.HeartRateZones
import app.stravadashboard.domain.WeeklyDistance
import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HrHistogram
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SecondsPerKm
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.model.paceOf
import app.stravadashboard.domain.trainingload.HrZone
import app.stravadashboard.domain.trainingload.HrZones
import app.stravadashboard.domain.trainingload.RampRate
import app.stravadashboard.domain.trainingload.TrainingLoadCalculator
import app.stravadashboard.domain.trainingload.TrimpCalculator
import app.stravadashboard.domain.workoutcompare.CompareCalculator
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Weeks of stored runs, newest first, with 005's load rules (031 R2, R5, R7). Pure. */
object CalendarBuilder {
    private const val DAYS_PER_WEEK = 7L

    /** [zones] is null when no valid LTHR is set: every load-based value is then null. */
    fun build(
        runs: List<RunActivity>,
        zones: HrZones?,
        today: LocalDate,
        weekCount: Int,
    ): TrainingCalendar {
        val current = WeeklyDistance.weekStartOf(today)
        // Runs before 005's window are pruned, so older weeks would only ever be empty.
        val oldest = WeeklyDistance.weekStartOf(TrainingLoadCalculator.windowStart(today))
        val available = ChronoUnit.WEEKS.between(oldest, current).toInt() + 1
        val byDate =
            runs
                .filter { it.isRun }
                .groupBy { it.localDate }
                .mapValues { (_, day) -> day.sortedBy { it.startLocal }.map { calendarRun(it, zones) } }
        val loads = zones?.let { TrainingLoadCalculator.dailyLoads(runs, it, today) }
        val next = current.plusWeeks(1)
        val past =
            (0 until minOf(weekCount, available)).map { back ->
                val start = current.minusWeeks(back.toLong())
                val days = days(start, byDate, today)
                val kind = if (back == 0) WeekKind.CURRENT else WeekKind.PAST
                CalendarWeek(start, kind, totals(start, days, loads, today, current), days)
            }
        val nextWeek = CalendarWeek(next, WeekKind.NEXT, null, days(next, byDate, today))
        return TrainingCalendar(listOf(nextWeek) + past, hasOlder = weekCount < available)
    }

    private fun days(
        start: LocalDate,
        byDate: Map<LocalDate, List<CalendarRun>>,
        today: LocalDate,
    ): List<CalendarDay> =
        (0 until DAYS_PER_WEEK).map { start.plusDays(it) }.map { CalendarDay(it, it == today, byDate[it].orEmpty()) }

    private fun calendarRun(
        run: RunActivity,
        zones: HrZones?,
    ): CalendarRun {
        val histogram = zones?.let { TrainingLoadCalculator.countedHistogram(run) }
        return CalendarRun(
            run = run,
            pace = CompareCalculator.averagePace(run),
            gap = gradeAdjustedPace(run.splits),
            load = histogram?.let { TrimpCalculator.load(it, zones) },
            zoneTime = histogram?.let { zoneTime(it, zones) },
            zoneSeconds = histogram?.let { HeartRateZones(Bpm(zones.lthrBpm)).seconds(it) },
        )
    }

    private fun zoneTime(
        histogram: HrHistogram,
        zones: HrZones,
    ): ZoneTime {
        val byZone =
            histogram.secondsByBpm.entries
                .groupingBy { zones.zoneOf(it.key) }
                .fold(0) { sum, entry -> sum + entry.value }
        return ZoneTime(byZone[HrZone.EASY] ?: 0, byZone[HrZone.SUBT] ?: 0, byZone[HrZone.HARD] ?: 0)
    }

    /** Time-weighted grade-adjusted speed of the splits that have one (old Strava runs only; FIT files have none). */
    private fun gradeAdjustedPace(splits: List<Split>?): SecondsPerKm? {
        val usable =
            splits.orEmpty().mapNotNull { split ->
                val seconds = split.movingTime.value.toDouble()
                split.gradeAdjustedSpeed
                    ?.value
                    ?.takeIf { it > 0 && seconds > 0 }
                    ?.let { seconds to it * seconds }
            }
        if (usable.isEmpty()) return null
        return paceOf(usable.sumOf { it.first }, usable.sumOf { it.second })
    }

    private fun totals(
        start: LocalDate,
        days: List<CalendarDay>,
        loads: Map<LocalDate, Double>?,
        today: LocalDate,
        current: LocalDate,
    ): WeekTotals {
        val runs = days.flatMap { it.runs }
        val ramp = loads?.let { RampRate.weekRamp(it, start, today, weekToDate = start == current) }
        val end = minOf(start.plusDays(DAYS_PER_WEEK - 1), today)
        val gains = runs.mapNotNull { CompareCalculator.elevationGain(it.run)?.value }
        val average = { days: Int -> loads?.let { TrainingLoadCalculator.rollingAverage(it, end, days) } }
        return WeekTotals(
            movingTime = Seconds(runs.sumOf { it.run.movingTime?.value ?: 0 }),
            distance = Meters(runs.sumOf { it.run.distance.value }),
            load = ramp?.load,
            elevationGain = gains.takeIf { it.isNotEmpty() }?.let { Meters(it.sum()) },
            fitness = average(TrainingLoadCalculator.FITNESS_DAYS),
            fatigue = average(TrainingLoadCalculator.FATIGUE_DAYS),
            rampPercent = ramp?.changePercent,
            rampWarning = ramp?.warning ?: false,
            zoneMix = runs.mapNotNull { it.zoneTime }.reduceOrNull(ZoneTime::plus)?.let(ZoneMix::of),
        )
    }
}
