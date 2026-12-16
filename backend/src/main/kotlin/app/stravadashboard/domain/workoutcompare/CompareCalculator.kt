package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.DistanceCurve
import app.stravadashboard.domain.HeartRateZones
import app.stravadashboard.domain.WeeklyZoneSplit
import app.stravadashboard.domain.longrundrift.HrDriftCalculator
import app.stravadashboard.domain.model.DriftStream
import app.stravadashboard.domain.model.HrDriftStatus
import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.SECONDS_PER_MINUTE
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SecondsPerKm
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.model.paceOf
import app.stravadashboard.domain.model.roundHalfUpToInt
import app.stravadashboard.domain.trainingload.TrainingLoadCalculator

/** Chart points, laps, time in zones and stats of one compared run (features 025 and 035). Pure. */
object CompareCalculator {
    const val CHART_BUCKET_SECONDS = 10
    const val SLOWEST_PLOTTED_PACE_SECONDS_PER_KM = 600
    private const val PERCENT = 100

    /** One point per 10-second bucket of the window, counted from its start; a bucket without a sample is a gap. */
    internal fun streamPoints(
        stream: RunStream,
        window: Span = Span(stream.start, stream.end),
    ): List<ComparePoint> {
        val times = stream.speed.times
        val origin = stream.curve.at(window.start.toDouble())
        var sample = 0
        return (window.start until window.end step CHART_BUCKET_SECONDS).map { start ->
            val end = minOf(start + CHART_BUCKET_SECONDS, window.end)
            while (sample < times.size && times[sample].value < start) sample++
            val hasSample = sample < times.size && times[sample].value < start + CHART_BUCKET_SECONDS
            ComparePoint(
                distance = Meters(stream.curve.at(end.toDouble()) - origin),
                time = Seconds(end - window.start),
                metrics = if (hasSample) plotted(Effort.of(stream, start.toDouble(), end.toDouble())) else Metrics(),
            )
        }
    }

    /** One point per stored per-km split, at its cumulative distance and moving time. */
    fun splitPoints(splits: List<Split>?): List<ComparePoint> {
        var meters = 0.0
        var seconds = 0
        return splits.orEmpty().sortedBy { it.index }.map { split ->
            meters += split.distance.value
            seconds += split.movingTime.value
            ComparePoint(Meters(meters), Seconds(seconds), plotted(Effort.of(split)))
        }
    }

    /** The file's laps on the whole run's axis, clipped to its samples. */
    internal fun streamLaps(stream: RunStream): List<LapBlock> =
        stream.laps.map { it to stream.span(it) }.filter { (_, span) -> span.end > span.start }.map { (timed, span) ->
            LapBlock(
                startDistance = Meters(stream.curve.at(span.start.toDouble())),
                endDistance = Meters(stream.curve.at(span.end.toDouble())),
                start = Seconds(span.start - stream.start),
                end = Seconds(span.end - stream.start),
                duration = timed.lap.elapsed,
                metrics = Effort.of(stream, span.start.toDouble(), span.end.toDouble()).metrics,
            )
        }

    /** The stored laps on the axis of the per-km [points]. They have no start time, so it is read off the points. */
    internal fun storedLaps(
        laps: List<Lap>?,
        points: List<ComparePoint>,
    ): List<LapBlock> {
        if (points.isEmpty()) return emptyList()
        val curve =
            DistanceCurve(listOf(Seconds(0)) + points.map { it.time }, listOf(Meters(0.0)) + points.map { it.distance })
        val total = points.last().distance.value
        val edges = laps.orEmpty().runningFold(0.0) { meters, lap -> meters + lap.distance.value }
        return laps
            .orEmpty()
            .mapIndexed { i, lap -> Triple(lap, edges[i], minOf(edges[i + 1], total)) }
            .filter { (lap, from, to) -> lap.elapsed.value > 0 && to > from }
            .map { (lap, from, to) ->
                LapBlock(
                    startDistance = Meters(from),
                    endDistance = Meters(to),
                    start = Seconds(roundHalfUpToInt(curve.timeAt(from))),
                    end = Seconds(roundHalfUpToInt(curve.timeAt(to))),
                    duration = lap.elapsed,
                    metrics = Effort.of(lap).metrics,
                )
            }
    }

    /** Time per zone over the whole run, from the stored histogram; the percentages add up to 100. */
    fun zoneTime(
        run: RunActivity,
        zones: HeartRateZones?,
    ): List<ZoneShare>? {
        val seconds = TrainingLoadCalculator.countedHistogram(run)?.let { zones?.seconds(it) }
        val total = seconds?.sum()?.takeIf { it > 0 } ?: return null
        val percents = WeeklyZoneSplit.apportion(seconds.map { it * PERCENT.toDouble() / total }, PERCENT)
        return seconds.zip(percents, ::ZoneShare)
    }

    /** Moving time over distance; null when either is missing or 0 (list rows and stats share it). */
    fun averagePace(run: RunActivity): SecondsPerKm? =
        movingTimeOf(run)?.let { paceOf(it.value.toDouble(), run.distance.value) }

    /** Sum of the positive per-km split elevation differences; null when no split has one. */
    fun elevationGain(run: RunActivity): Meters? =
        run.splits
            ?.mapNotNull { it.elevationDifference?.value }
            ?.takeIf { it.isNotEmpty() }
            ?.let { diffs -> Meters(diffs.sumOf { maxOf(it, 0.0) }) }

    private fun movingTimeOf(run: RunActivity): Seconds? =
        run.movingTime?.takeIf { it.value > 0 && run.distance.value > 0 }

    /** [drift] is this request's stream, used for drift when no stored long-run drift exists. */
    fun stats(
        run: RunActivity,
        drift: DriftStream?,
    ): CompareStats {
        val meters = run.distance.value
        val moving = movingTimeOf(run)
        val heartRate = run.averageHeartRateBpm?.takeIf { it > 0 }
        val minutes = moving?.let { it.value.toDouble() / SECONDS_PER_MINUTE }
        return CompareStats(
            distance = run.distance,
            movingTime = run.movingTime,
            pace = averagePace(run),
            averageHeartRateBpm = heartRate,
            elevationGain = elevationGain(run),
            efficiency = if (minutes != null && heartRate != null) meters / minutes / heartRate else null,
            driftPct =
                run.hrDrift?.takeIf { it.status == HrDriftStatus.COMPUTED }?.driftPct
                    ?: drift?.let(HrDriftCalculator::compute)?.takeIf { it.status == HrDriftStatus.COMPUTED }?.driftPct,
        )
    }

    /** Walking and standing would squeeze the pace graph, so they are gaps in it. */
    private fun plotted(effort: Effort): Metrics =
        effort.metrics.let { m -> m.copy(pace = m.pace?.takeIf { it.value <= SLOWEST_PLOTTED_PACE_SECONDS_PER_KM }) }
}
