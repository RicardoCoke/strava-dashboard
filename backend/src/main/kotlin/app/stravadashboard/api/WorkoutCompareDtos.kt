package app.stravadashboard.api

import kotlinx.serialization.Serializable

// The JSON contract of GET /api/workout-compare/runs and GET /api/workout-compare
// (see docs/features/035-compare-stacked-graphs/specs.md).
// Mirrored by frontend/src/app/core/api/workout-compare.models.ts.

@Serializable
data class CompareRunsResponse(
    val runs: List<CompareRunItemDto>,
)

@Serializable
data class CompareRunItemDto(
    val id: Long,
    val date: String,
    val name: String,
    val typeKey: String,
    val distanceKm: Double,
    val averagePaceSecondsPerKm: Int?,
    val treadmill: Boolean,
)

@Serializable
data class WorkoutCompareResponse(
    val resolution: String,
    val coarse: CoarseDto?,
    val zones: HeartRateZonesDto?,
    val runs: List<CompareRunDto>,
    /** Earlier, then later; null exactly when [intervalsUnavailable] isn't. */
    val intervals: List<ChartDto>?,
    val intervalsUnavailable: IntervalsUnavailableDto?,
    val table: CompareTableDto,
)

@Serializable
data class ChartDto(
    val points: List<ComparePointDto>,
    val laps: List<LapBlockDto>,
)

@Serializable
data class IntervalsUnavailableDto(
    val reason: String,
    val runId: Long?,
)

@Serializable
data class CoarseDto(
    val reason: String,
    val runId: Long?,
    val retryAfter: String?,
)

@Serializable
data class CompareRunDto(
    val id: Long,
    val date: String,
    val name: String,
    val typeKey: String,
    val treadmill: Boolean,
    val stats: CompareStatsDto,
    val points: List<ComparePointDto>,
    val laps: List<LapBlockDto>,
    /** Z1 to Z7, or null. */
    val zoneTime: List<ZoneShareDto>?,
)

@Serializable
data class ZoneShareDto(
    val seconds: Int,
    val percent: Int,
)

@Serializable
data class CompareStatsDto(
    val distanceKm: Double,
    val movingTimeSeconds: Int?,
    val averagePaceSecondsPerKm: Int?,
    val averageHeartRateBpm: Int?,
    val elevationGainMeters: Int?,
    val efficiencyFactor: Double?,
    val hrDriftPct: Double?,
)

@Serializable
data class ComparePointDto(
    val distanceKm: Double,
    val timeSeconds: Int,
    val paceSecondsPerKm: Int?,
    val heartRateBpm: Int?,
    val powerWatts: Int?,
    val cadenceSpm: Int?,
)

@Serializable
data class LapBlockDto(
    val startKm: Double,
    val endKm: Double,
    val startSeconds: Int,
    val endSeconds: Int,
    val durationSeconds: Int,
    val paceSecondsPerKm: Int?,
    val powerWatts: Int?,
    val heartRateBpm: Int?,
    /** 1 to 7. */
    val zone: Int?,
    val lthrPercent: Int?,
)

@Serializable
data class CompareTableDto(
    val mode: String,
    val pieceMinutes: Int?,
    val piecesRunId: Long?,
    val average: CompareRowDto?,
    val rows: List<CompareRowDto>,
)

@Serializable
data class CompareRowDto(
    val earlier: CompareCellDto?,
    val later: CompareCellDto?,
    val paceDiffSecondsPerKm: Int?,
    val heartRateDiffBpm: Int?,
    val powerDiffWatts: Int?,
    val cadenceDiffSpm: Int?,
)

@Serializable
data class CompareCellDto(
    val paceSecondsPerKm: Int?,
    val heartRateBpm: Int?,
    val powerWatts: Int?,
    val cadenceSpm: Int?,
)
