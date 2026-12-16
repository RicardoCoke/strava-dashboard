package app.stravadashboard.domain.ports

import app.stravadashboard.domain.model.ActivityId
import app.stravadashboard.domain.model.DriftStream
import app.stravadashboard.domain.model.HeartRateStream
import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SpeedStream
import app.stravadashboard.domain.model.Split
import java.time.Instant
import java.time.LocalDateTime

data class ActivitySummary(
    val id: ActivityId,
    val name: String,
    val sportType: String,
    val startUtc: Instant,
    val startLocal: LocalDateTime,
    val distance: Meters,
    val averageHeartRateBpm: Double?,
    val trainer: Boolean,
)

data class ActivityDetail(
    val description: String?,
    val laps: List<Lap>,
    val movingTime: Seconds = Seconds(0),
    val splits: List<Split> = emptyList(),
)

/** Outcome of a call to the activity source. Expected failures are values, not exceptions. */
sealed interface SourceResult<out T> {
    data class Success<T>(
        val value: T,
    ) : SourceResult<T>

    /** The resource doesn't exist (or, for streams, has no usable speed data). */
    data object NotFound : SourceResult<Nothing>

    data class RateLimited(
        val until: Instant,
    ) : SourceResult<Nothing>

    data object Unavailable : SourceResult<Nothing>
}

interface ActivitySource {
    suspend fun listActivities(
        after: Instant,
        page: Int,
        perPage: Int,
    ): SourceResult<List<ActivitySummary>>

    suspend fun activityDetail(id: ActivityId): SourceResult<ActivityDetail>

    suspend fun speedStream(id: ActivityId): SourceResult<SpeedStream>

    /** Time and heart rate only; no usable heart-rate data counts as [SourceResult.NotFound]. */
    suspend fun heartRateStream(id: ActivityId): SourceResult<HeartRateStream>

    /** Time, speed, heart rate and, when known, moving (feature 013); no speed or HR is [SourceResult.NotFound]. */
    suspend fun driftStream(id: ActivityId): SourceResult<DriftStream>

    /** Everything the compare page shows, in one call (feature 035); no speed is [SourceResult.NotFound]. */
    suspend fun runStream(id: ActivityId): SourceResult<RunStream>
}
