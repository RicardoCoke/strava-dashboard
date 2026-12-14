package app.stravadashboard.domain.weight

import java.time.LocalDate

/** The chart days (feature 032, R3): rangeStart to today + 14, with the weigh-in, the centred trend and the band. */
object WeightSeries {
    fun build(
        weighIns: List<WeighIn>,
        rangeStart: LocalDate,
        today: LocalDate,
    ): List<WeightDay> {
        val byDate = weighIns.associate { it.date to it.weight }
        val band = WeightProjection.band(weighIns, today)
        return generateSequence(rangeStart) { it.plusDays(1) }
            .takeWhile { it <= today.plusDays(WeightPolicy.PROJECTION_DAYS) }
            .map { date ->
                val past = date <= today
                WeightDay(
                    date = date,
                    weight = if (past) byDate[date] else null,
                    trendKg = if (past) trend(byDate, date, today) else null,
                    bandLowerKg = band[date]?.start,
                    bandUpperKg = band[date]?.endInclusive,
                )
            }.toList()
    }

    /** Mean of the weigh-ins within 3 days either side (never after today); null when there are none. */
    private fun trend(
        byDate: Map<LocalDate, Kg>,
        date: LocalDate,
        today: LocalDate,
    ): Double? {
        val last = minOf(date.plusDays(WeightPolicy.TREND_HALF_WINDOW_DAYS), today)
        val window = date.minusDays(WeightPolicy.TREND_HALF_WINDOW_DAYS)..last
        return byDate
            .filterKeys { it in window }
            .values
            .map { it.value }
            .takeIf { it.isNotEmpty() }
            ?.average()
    }
}
