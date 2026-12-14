package app.stravadashboard.testsupport

import app.stravadashboard.domain.ports.WeightSource
import app.stravadashboard.domain.weight.Kg
import app.stravadashboard.domain.weight.WeighIn
import app.stravadashboard.domain.weight.WeightFetchResult
import java.time.LocalDate

// All weights here are invented.

/** Wednesday 2026-12-09: "today" in the 032 spec examples. */
val WEIGHT_TODAY: LocalDate = LocalDate.of(2026, 12, 9)

fun weighIn(
    daysBeforeToday: Long,
    kg: Double,
    today: LocalDate = WEIGHT_TODAY,
): WeighIn = WeighIn(today.minusDays(daysBeforeToday), Kg(kg))

/** An in-memory Garmin weight endpoint: returns [result], records each requested range and runs [onFetch] first. */
class FakeWeightSource(
    var result: WeightFetchResult = WeightFetchResult.Ok(emptyList()),
    var onFetch: () -> Unit = {},
) : WeightSource {
    val ranges = mutableListOf<Pair<LocalDate, LocalDate>>()

    override suspend fun fetch(
        oldest: LocalDate,
        newest: LocalDate,
    ): WeightFetchResult {
        onFetch()
        ranges += oldest to newest
        return result
    }
}
