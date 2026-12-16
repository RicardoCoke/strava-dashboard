package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.StreamRepPaceFinder
import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.RunType
import app.stravadashboard.domain.model.SECONDS_PER_MINUTE
import app.stravadashboard.domain.model.TimedLap
import app.stravadashboard.domain.vo2max.RepLapFinder

/** A window of a run, in stream seconds. */
internal data class Span(
    val start: Int,
    val end: Int,
)

/** The lap's window, kept inside the samples. */
internal fun RunStream.span(timed: TimedLap): Span =
    Span(maxOf(timed.start.value, start), minOf(timed.start.value + timed.lap.elapsed.value, end))

/** Finds the work reps of an `NxM` session (feature 035, R8). Pure. */
internal object RepLaps {
    // In percent of the planned length, so a rep cut short or run a little long is still a rep.
    private const val SHORTEST_PERCENT = 50
    private const val LONGEST_PERCENT = 115
    private const val PERCENT = 100
    private const val SLOWEST_SHARE_OF_FASTEST = 0.85
    private val AUTO_LAP_METERS = 990.0..1010.0

    /** The positions of the rep laps in [laps]; null when the laps don't fit the session. */
    fun find(
        laps: List<Lap>,
        workout: RunType.Workout,
        treadmill: Boolean,
    ): List<Int>? {
        val planned = workout.minutes * SECONDS_PER_MINUTE
        val candidates =
            laps.filter {
                it.elapsed.value * PERCENT in planned * SHORTEST_PERCENT..planned * LONGEST_PERCENT &&
                    it.distance.value > 0
            }
        if (candidates.size < workout.reps) return null
        val reps = RepLapFinder.strongest(candidates, workout.reps, treadmill)
        val positions = laps.indices.filter { laps[it] in reps }
        val speeds = reps.map { it.distance.value / it.elapsed.value }
        val fits =
            positions.zipWithNext().all { (a, b) -> b - a > 1 } &&
                reps.any { it.distance.value !in AUTO_LAP_METERS } &&
                (treadmill || speeds.min() >= SLOWEST_SHARE_OF_FASTEST * speeds.max())
        return positions.takeIf { fits }
    }

    /** From the file's laps, else the N fastest windows of exactly M minutes; null when neither works. */
    fun spans(
        stream: RunStream,
        workout: RunType.Workout,
        treadmill: Boolean,
    ): List<Span>? =
        find(stream.laps.map { it.lap }, workout, treadmill)
            ?.map { stream.span(stream.laps[it]) }
            ?.takeIf { spans -> spans.all { it.end > it.start } }
            ?: StreamRepPaceFinder.windows(stream.speed, workout)?.map {
                val start = it.startSeconds.toInt()
                Span(start, start + workout.minutes * SECONDS_PER_MINUTE)
            }
}
