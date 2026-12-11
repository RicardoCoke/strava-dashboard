package app.stravadashboard.domain.rings

import app.stravadashboard.domain.wellness.WellnessFetchResult
import java.time.Instant
import java.time.LocalDate

/** One all-day heart-rate sample; [bpm] is null when the watch had no reading. */
data class HrSample(
    val at: Instant,
    val bpm: Int?,
)

/** One day from Garmin for the rings: the night's sleep and, when asked for, the day's heart-rate samples. */
data class DayReading(
    val sleepSeconds: Int?,
    val heartRate: List<HrSample>?,
)

sealed interface DayFetchResult {
    data class Ok(
        val reading: DayReading,
    ) : DayFetchResult

    data class Failed(
        val result: WellnessFetchResult,
    ) : DayFetchResult
}

/** What is cached per day: sleep in seconds and the unrounded day strain (0 to 21), both null when missing. */
data class RingDay(
    val sleepSeconds: Int?,
    val strain: Double?,
)

enum class RecoveryZone { GREEN, YELLOW, RED }

/** A ring's unrounded value and its 30-day baseline (null with fewer than 3 days). */
data class RingValue(
    val value: Double,
    val baseline: Double?,
)

/** One day of the Recovery page's history (feature 023); unrounded, null when it can't be computed. */
data class RingsHistoryDay(
    val date: LocalDate,
    val sleep: Double?,
    val recovery: Double?,
    val strain: Double?,
    val sick: SickMark? = null,
)

/** The history days and the day the "Are you sick?" banner asks about, if any (feature 026). */
data class RingsHistory(
    val days: List<RingsHistoryDay>,
    val sickPromptDate: LocalDate?,
)

data class RingsView(
    val date: LocalDate,
    val sleep: RingValue?,
    val recovery: RingValue?,
    val strain: RingValue?,
)
