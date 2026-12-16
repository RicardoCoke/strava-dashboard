package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.Seconds

/** A place or a length on the x-axis, in both units: the page can show either. */
private data class Extent(
    val seconds: Int,
    val meters: Double,
) {
    operator fun plus(other: Extent): Extent = Extent(seconds + other.seconds, meters + other.meters)

    fun longest(other: Extent?): Extent =
        if (other == null) this else Extent(maxOf(seconds, other.seconds), maxOf(meters, other.meters))
}

/**
 * The intervals-only view (feature 035, R9): both runs without warm-up and cool-down, with rep N of both starting at
 * the same place. Each rep and the recovery after it get a slot as long as the longer run needs. Pure.
 */
internal object IntervalLayout {
    fun of(
        earlier: ComparedRun,
        later: ComparedRun,
    ): Intervals {
        val sides = listOf(earlier, later)
        val missing = sides.firstOrNull { it.repSpans == null }
        return when {
            sides.any { it.workout == null } -> Intervals.Unavailable(IntervalsReason.NOT_BOTH_WORKOUTS)
            sides.any { it.stream == null } -> Intervals.Unavailable(IntervalsReason.NO_DETAILED_DATA)
            missing != null -> Intervals.Unavailable(IntervalsReason.REPS_NOT_FOUND, missing.run.id)
            else -> {
                val (a, b) = sides.map { Segments(requireNotNull(it.stream), requireNotNull(it.repSpans)) }
                val slots =
                    (0 until maxOf(a.lengths.size, b.lengths.size)).map { k ->
                        (a.lengths.getOrNull(k) ?: b.lengths[k]).longest(b.lengths.getOrNull(k))
                    }
                val starts = slots.runningFold(Extent(0, 0.0), Extent::plus)
                Intervals.Available(a.placed(starts), b.placed(starts))
            }
        }
    }

    /** One run cut at its rep starts: segment k is rep k and the recovery after it, the last one the rep only. */
    private class Segments(
        private val stream: RunStream,
        private val reps: List<Span>,
    ) {
        private val ends = reps.drop(1).map { it.start } + reps.last().end
        val lengths: List<Extent> =
            reps.zip(ends) { rep, end -> Extent(end - rep.start, metersAt(end) - metersAt(rep.start)) }

        private fun metersAt(second: Int): Double = stream.curve.at(second.toDouble())

        fun placed(starts: List<Extent>): ChartData =
            ChartData(
                points = reps.indices.flatMap { k -> gapBefore(k, starts) + points(k, starts[k]) },
                laps = reps.indices.flatMap { k -> blocks(k, starts[k]) },
            )

        /** An empty point where the slot starts, when the segment before it ended earlier, so the line breaks. */
        private fun gapBefore(
            k: Int,
            starts: List<Extent>,
        ): List<ComparePoint> =
            if (k > 0 && starts[k - 1] + lengths[k - 1] != starts[k]) {
                listOf(ComparePoint(Meters(starts[k].meters), Seconds(starts[k].seconds)))
            } else {
                emptyList()
            }

        private fun points(
            k: Int,
            at: Extent,
        ): List<ComparePoint> =
            CompareCalculator.streamPoints(stream, Span(reps[k].start, ends[k])).map {
                it.copy(distance = Meters(it.distance.value + at.meters), time = Seconds(it.time.value + at.seconds))
            }

        private fun blocks(
            k: Int,
            at: Extent,
        ): List<LapBlock> {
            val rep = reps[k]
            return listOf(rep, Span(rep.end, ends[k])).filter { it.end > it.start }.map { span ->
                LapBlock(
                    startDistance = Meters(at.meters + (metersAt(span.start) - metersAt(rep.start))),
                    endDistance = Meters(at.meters + (metersAt(span.end) - metersAt(rep.start))),
                    start = Seconds(at.seconds + span.start - rep.start),
                    end = Seconds(at.seconds + span.end - rep.start),
                    duration = Seconds(span.end - span.start),
                    metrics = Effort.of(stream, span.start.toDouble(), span.end.toDouble()).metrics,
                )
            }
        }
    }
}
