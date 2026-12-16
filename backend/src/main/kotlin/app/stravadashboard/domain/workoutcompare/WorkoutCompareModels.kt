package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.HeartRateZones
import app.stravadashboard.domain.model.ActivityId
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SecondsPerKm
import java.time.Instant

enum class CompareFilter { ALL, WORKOUTS, LONG, EASY }

enum class Resolution { STREAM, SPLITS }

enum class CoarseReason {
    NOT_CONFIGURED,
    BEFORE_GARMIN,
    NO_DETAIL_FILE,
    CALL_LIMIT,
    RATE_LIMITED,
    GARMIN_UNAVAILABLE,
}

/** Why both runs are shown from per-km splits. */
data class Coarse(
    val reason: CoarseReason,
    val runId: ActivityId? = null,
    val retryAfter: Instant? = null,
)

/** Over one stretch of a run; null where there is no data. Only the pace is rounded. */
data class Metrics(
    val pace: SecondsPerKm? = null,
    val heartRate: Double? = null,
    val power: Double? = null,
    val cadence: Double? = null,
)

data class ComparePoint(
    val distance: Meters,
    val time: Seconds,
    val metrics: Metrics = Metrics(),
)

/** A lap at its place on the x-axis; in the intervals-only view, a rep or the recovery after it. */
data class LapBlock(
    val startDistance: Meters,
    val endDistance: Meters,
    val start: Seconds,
    val end: Seconds,
    val duration: Seconds,
    val metrics: Metrics,
)

data class ChartData(
    val points: List<ComparePoint>,
    val laps: List<LapBlock>,
)

data class CompareStats(
    val distance: Meters,
    val movingTime: Seconds?,
    val pace: SecondsPerKm?,
    val averageHeartRateBpm: Double?,
    val elevationGain: Meters?,
    val efficiency: Double?,
    val driftPct: Double?,
)

data class CompareRow(
    val earlier: Metrics?,
    val later: Metrics?,
)

enum class TableMode { REPS, PIECES, KM }

/** [average] covers all of each run's own rows; null only without rows. */
data class CompareTable(
    val mode: TableMode,
    val average: CompareRow?,
    val rows: List<CompareRow>,
    val pieceMinutes: Int? = null,
    val piecesRunId: ActivityId? = null,
)

enum class IntervalsReason { NOT_BOTH_WORKOUTS, NO_DETAILED_DATA, REPS_NOT_FOUND }

sealed interface Intervals {
    data class Available(
        val earlier: ChartData,
        val later: ChartData,
    ) : Intervals

    data class Unavailable(
        val reason: IntervalsReason,
        val runId: ActivityId? = null,
    ) : Intervals
}

data class ZoneShare(
    val seconds: Int,
    val percent: Int,
)

/** [zoneTime] has the seven zones in order; null without counted heart-rate time or an LTHR. */
data class CompareSide(
    val run: RunActivity,
    val stats: CompareStats,
    val chart: ChartData,
    val zoneTime: List<ZoneShare>?,
)

data class WorkoutComparison(
    val resolution: Resolution,
    val coarse: Coarse?,
    val zones: HeartRateZones?,
    val earlier: CompareSide,
    val later: CompareSide,
    val intervals: Intervals,
    val table: CompareTable,
)

sealed interface CompareOutcome {
    data class Found(
        val comparison: WorkoutComparison,
    ) : CompareOutcome

    data object RunNotFound : CompareOutcome
}
