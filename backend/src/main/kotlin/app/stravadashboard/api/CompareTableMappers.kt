package app.stravadashboard.api

import app.stravadashboard.domain.model.roundHalfUpToInt
import app.stravadashboard.domain.workoutcompare.CompareRow
import app.stravadashboard.domain.workoutcompare.CompareTable
import app.stravadashboard.domain.workoutcompare.Metrics

internal fun CompareTable.toDto(): CompareTableDto =
    CompareTableDto(
        mode = mode.name.lowercase(),
        pieceMinutes = pieceMinutes,
        piecesRunId = piecesRunId?.value,
        average = average?.toDto(),
        rows = rows.map { it.toDto() },
    )

/** Differences are later − earlier, from the rounded values the page shows. */
private fun CompareRow.toDto(): CompareRowDto {
    val a = earlier?.toDto()
    val b = later?.toDto()
    return CompareRowDto(
        earlier = a,
        later = b,
        paceDiffSecondsPerKm = difference(a?.paceSecondsPerKm, b?.paceSecondsPerKm),
        heartRateDiffBpm = difference(a?.heartRateBpm, b?.heartRateBpm),
        powerDiffWatts = difference(a?.powerWatts, b?.powerWatts),
        cadenceDiffSpm = difference(a?.cadenceSpm, b?.cadenceSpm),
    )
}

private fun difference(
    earlier: Int?,
    later: Int?,
): Int? = if (earlier != null && later != null) later - earlier else null

internal fun Metrics.toDto(): CompareCellDto =
    CompareCellDto(
        pace?.value,
        heartRate?.let(::roundHalfUpToInt),
        power?.let(::roundHalfUpToInt),
        cadence?.let(::roundHalfUpToInt),
    )
