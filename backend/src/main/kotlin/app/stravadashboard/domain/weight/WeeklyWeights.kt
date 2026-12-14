package app.stravadashboard.domain.weight

import app.stravadashboard.domain.model.roundOneDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.TreeMap

/**
 * Monday–Sunday averages (feature 032, R5) for every week overlapping the range, newest first. A week uses all its
 * weigh-ins, also those before rangeStart, and compares with the latest earlier week that has any.
 */
object WeeklyWeights {
    fun build(
        weighIns: List<WeighIn>,
        rangeStart: LocalDate,
        today: LocalDate,
    ): List<WeekAverage> {
        val averages =
            TreeMap(
                weighIns
                    .filter { it.date <= today }
                    .groupBy { weekStart(it.date) }
                    .mapValues { (_, week) -> roundOneDecimal(week.map { it.weight.value }.average()) },
            )
        val current = weekStart(today)
        return generateSequence(current) { it.minusWeeks(1) }
            .takeWhile { it >= weekStart(rangeStart) }
            .map { start ->
                val average = averages[start]
                val previous = averages.lowerEntry(start)?.value
                WeekAverage(
                    weekStart = start,
                    averageKg = average,
                    changeKg = if (average != null && previous != null) roundOneDecimal(average - previous) else null,
                    inProgress = start == current,
                )
            }.toList()
    }

    private fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
