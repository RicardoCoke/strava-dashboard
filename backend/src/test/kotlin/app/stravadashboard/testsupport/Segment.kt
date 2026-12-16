package app.stravadashboard.testsupport

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.DriftStream
import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.MetersPerSecond
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SpeedStream
import app.stravadashboard.domain.model.TimedLap
import app.stravadashboard.domain.model.ValueStream

// All streams here are invented.

/** [seconds] of 1 Hz samples at [speed] m/s and [bpm]. */
data class Segment(
    val seconds: Int,
    val speed: Double,
    val bpm: Int,
    val watts: Int = 280,
    val spm: Int = 176,
)

fun driftStream(vararg segments: Segment): DriftStream {
    val samples = segments.flatMap { s -> List(s.seconds) { s } }
    return DriftStream(
        times = samples.indices.map(::Seconds),
        speeds = samples.map { MetersPerSecond(it.speed) },
        bpm = samples.map { Bpm(it.bpm) },
        moving = null,
    )
}

/** A 5-minute warm-up, then [reps] reps of [repSeconds] with a [recoverySeconds] jog after each. */
@Suppress("LongParameterList")
fun intervalStream(
    reps: Int,
    repSeconds: Int,
    rep: List<Segment> = listOf(Segment(repSeconds, 4.0, 170)),
    recoverySeconds: Int = 120,
    recovery: Segment = Segment(recoverySeconds, 2.5, 140),
): DriftStream =
    driftStream(
        Segment(300, 2.5, 130),
        *(1..reps).flatMap { rep + recovery }.toTypedArray(),
    )

fun DriftStream.toRunStream(withHr: Boolean = true): RunStream =
    RunStream(SpeedStream(times, speeds), this.takeIf { withHr })

/** One lap per segment, with the exact distance, power and cadence a Garmin file would have. */
fun lappedStream(segments: List<Segment>): RunStream {
    val samples = segments.flatMap { s -> List(s.seconds) { s } }.let { it + it.last() }
    val drift = driftStream(*segments.toTypedArray(), segments.last().copy(seconds = 1))
    return RunStream(
        speed = SpeedStream(drift.times, drift.speeds),
        drift = drift,
        distance = samples.dropLast(1).runningFold(0.0) { meters, s -> meters + s.speed }.map(::Meters),
        power = ValueStream(drift.times, samples.map { it.watts.toDouble() }),
        cadence = ValueStream(drift.times, samples.map { it.spm.toDouble() }),
        laps =
            segments.zip(segments.runningFold(0) { start, s -> start + s.seconds }) { s, start ->
                TimedLap(lapOf(segments.indexOfFirst { it === s } + 1, s), Seconds(start))
            },
    )
}

fun laps(segments: List<Segment>): List<Lap> = segments.mapIndexed { i, s -> lapOf(i + 1, s) }

private fun lapOf(
    index: Int,
    segment: Segment,
): Lap = Lap(index, Seconds(segment.seconds), Meters(segment.seconds * segment.speed), segment.bpm.toDouble())
