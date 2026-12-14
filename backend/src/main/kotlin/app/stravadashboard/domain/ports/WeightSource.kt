package app.stravadashboard.domain.ports

import app.stravadashboard.domain.weight.WeightFetchResult
import java.time.LocalDate

/** Weigh-ins from Garmin Connect (feature 032) or Withings (033), for [oldest] to [newest] inclusive. */
interface WeightSource {
    suspend fun fetch(
        oldest: LocalDate,
        newest: LocalDate,
    ): WeightFetchResult
}
