package app.stravadashboard.api

import app.stravadashboard.domain.HeartRateZones
import app.stravadashboard.domain.RunClassifier
import app.stravadashboard.domain.model.METERS_PER_KM
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.roundHalfUpToInt
import app.stravadashboard.domain.model.roundOneDecimal
import app.stravadashboard.domain.model.toKmOneDecimal
import app.stravadashboard.domain.workoutcompare.ChartData
import app.stravadashboard.domain.workoutcompare.Coarse
import app.stravadashboard.domain.workoutcompare.CompareCalculator
import app.stravadashboard.domain.workoutcompare.ComparePoint
import app.stravadashboard.domain.workoutcompare.CompareSide
import app.stravadashboard.domain.workoutcompare.Intervals
import app.stravadashboard.domain.workoutcompare.LapBlock
import app.stravadashboard.domain.workoutcompare.WorkoutComparison

fun List<RunActivity>.toCompareRunsDto(): CompareRunsResponse =
    CompareRunsResponse(
        map { run ->
            CompareRunItemDto(
                id = run.id.value,
                date = run.localDate.toString(),
                name = run.name,
                typeKey = RunClassifier.classify(run).key,
                distanceKm = run.distance.toKmOneDecimal(),
                averagePaceSecondsPerKm = CompareCalculator.averagePace(run)?.value,
                treadmill = run.trainer,
            )
        },
    )

fun WorkoutComparison.toDto(): WorkoutCompareResponse =
    WorkoutCompareResponse(
        resolution = resolution.name.lowercase(),
        coarse = coarse?.toDto(),
        zones = zones?.toDto(),
        runs = listOf(earlier.toDto(zones), later.toDto(zones)),
        intervals =
            (intervals as? Intervals.Available)?.let { listOf(it.earlier.toDto(zones), it.later.toDto(zones)) },
        intervalsUnavailable =
            (intervals as? Intervals.Unavailable)?.let {
                IntervalsUnavailableDto(camelCase(it.reason.name), it.runId?.value)
            },
        table = table.toDto(),
    )

private fun Coarse.toDto(): CoarseDto = CoarseDto(camelCase(reason.name), runId?.value, retryAfter?.toString())

private fun CompareSide.toDto(zones: HeartRateZones?): CompareRunDto {
    val chart = chart.toDto(zones)
    return CompareRunDto(
        id = run.id.value,
        date = run.localDate.toString(),
        name = run.name,
        typeKey = RunClassifier.classify(run).key,
        treadmill = run.trainer,
        stats =
            CompareStatsDto(
                distanceKm = stats.distance.toKmOneDecimal(),
                movingTimeSeconds = stats.movingTime?.value,
                averagePaceSecondsPerKm = stats.pace?.value,
                averageHeartRateBpm = stats.averageHeartRateBpm?.let(::roundHalfUpToInt),
                elevationGainMeters = stats.elevationGain?.value?.let(::roundHalfUpToInt),
                efficiencyFactor = stats.efficiency?.let(::roundEfficiency),
                hrDriftPct = stats.driftPct?.let(::roundOneDecimal),
            ),
        points = chart.points,
        laps = chart.laps,
        zoneTime = zoneTime?.map { ZoneShareDto(it.seconds, it.percent) },
    )
}

private fun ChartData.toDto(zones: HeartRateZones?): ChartDto =
    ChartDto(points.map { it.toDto() }, laps.map { it.toDto(zones) })

private fun ComparePoint.toDto(): ComparePointDto {
    val cell = metrics.toDto()
    return ComparePointDto(
        distanceKm = toKm(distance),
        timeSeconds = time.value,
        paceSecondsPerKm = cell.paceSecondsPerKm,
        heartRateBpm = cell.heartRateBpm,
        powerWatts = cell.powerWatts,
        cadenceSpm = cell.cadenceSpm,
    )
}

/** Zone and percentage come from the rounded heart rate, the one the page shows. */
private fun LapBlock.toDto(zones: HeartRateZones?): LapBlockDto {
    val cell = metrics.toDto()
    return LapBlockDto(
        startKm = toKm(startDistance),
        endKm = toKm(endDistance),
        startSeconds = start.value,
        endSeconds = end.value,
        durationSeconds = duration.value,
        paceSecondsPerKm = cell.paceSecondsPerKm,
        powerWatts = cell.powerWatts,
        heartRateBpm = cell.heartRateBpm,
        zone = cell.heartRateBpm?.let { zones?.indexOf(it) }?.plus(1),
        lthrPercent = cell.heartRateBpm?.let { zones?.percentOf(it) },
    )
}

/** Kilometres with three decimals. */
private fun toKm(distance: Meters): Double = roundHalfUpToInt(distance.value) / METERS_PER_KM

private val WORD_BREAK = Regex("_([a-z])")

/** `NO_DETAIL_FILE` → `noDetailFile`. */
private fun camelCase(name: String): String = name.lowercase().replace(WORD_BREAK) { it.groupValues[1].uppercase() }
