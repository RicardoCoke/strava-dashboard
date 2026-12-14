package app.stravadashboard.domain.weight

import app.stravadashboard.domain.wellness.WellnessFetchResult
import java.time.LocalDate

@JvmInline
value class Kg(
    val value: Double,
)

/** The first valid weigh-in of a Garmin local date (feature 032). */
data class WeighIn(
    val date: LocalDate,
    val weight: Kg,
)

sealed interface WeightFetchResult {
    data class Ok(
        val weighIns: List<WeighIn>,
    ) : WeightFetchResult

    data class Failed(
        val result: WellnessFetchResult,
    ) : WeightFetchResult
}

/** One chart day, unrounded; values are null where there is no data. */
data class WeightDay(
    val date: LocalDate,
    val weight: Kg?,
    val trendKg: Double?,
    val bandLowerKg: Double?,
    val bandUpperKg: Double?,
)

/** Already rounded to 1 decimal, because the change is defined on the rounded averages (AC5.3). */
data class WeekAverage(
    val weekStart: LocalDate,
    val averageKg: Double?,
    val changeKg: Double?,
    val inProgress: Boolean,
)

/** [withings] is null when Withings isn't offered for this person (feature 033). */
data class WeightHistory(
    val days: List<WeightDay>,
    val weeks: List<WeekAverage>,
    val withings: WithingsStatus? = null,
)
