package app.stravadashboard.api

import kotlinx.serialization.Serializable

// The JSON contract of GET /api/weight (see docs/features/032-weight-tracker/specs.md).
// Mirrored by frontend/src/app/core/api/weight.models.ts.

@Serializable
data class WeightResponse(
    val days: List<WeightDayDto>,
    val weeks: List<WeightWeekDto>,
    /** "notConnected", "connected", "disconnected", or null where Withings isn't offered (feature 033). */
    val withings: String?,
)

@Serializable
data class WeightDayDto(
    val date: String,
    val weightKg: Double?,
    val trendKg: Double?,
    val bandLowerKg: Double?,
    val bandUpperKg: Double?,
)

@Serializable
data class WeightWeekDto(
    val weekStart: String,
    val weekEnd: String,
    val averageKg: Double?,
    val changeKg: Double?,
    val inProgress: Boolean,
)
