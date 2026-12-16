package app.stravadashboard.api

import app.stravadashboard.domain.HeartRateZones
import kotlinx.serialization.Serializable

// Sent with the compare page and the weekly distance bars (see docs/features/035-compare-stacked-graphs/specs.md).
// Mirrored by frontend/src/app/core/api/heart-rate-zones.models.ts.

@Serializable
data class HeartRateZonesDto(
    val lthrBpm: Int,
    val label: String,
    /** Z1 to Z7. */
    val zones: List<HeartRateZoneDto>,
)

@Serializable
data class HeartRateZoneDto(
    val name: String,
    val percentRange: String,
    val bpmRange: String,
)

internal fun HeartRateZones.toDto(): HeartRateZonesDto =
    HeartRateZonesDto(
        lthrBpm = lthr.value,
        label =
            "Zones from LTHR ${lthr.value} bpm: " +
                zones.withIndex().joinToString(" · ") { (i, zone) -> "Z${i + 1} ${zone.name} ${zone.bpmRange}" },
        zones = zones.map { HeartRateZoneDto(it.name, it.percentRange, it.bpmRange) },
    )
