package app.stravadashboard.domain.model

import app.stravadashboard.domain.DistanceCurve

/** One value per entry at its own time; samples without the value are left out. */
data class ValueStream(
    val times: List<Seconds>,
    val values: List<Double>,
)

/** A lap of the activity file. [start] counts from the first record, like the streams. */
data class TimedLap(
    val lap: Lap,
    val start: Seconds,
)

/**
 * One run's samples for one comparison (features 025 and 035); never stored. [distance] is the source's own cumulative
 * distance at each speed sample. Everything but the speed is null or empty when the file doesn't have it.
 */
class RunStream(
    val speed: SpeedStream,
    val drift: DriftStream? = null,
    val distance: List<Meters>? = null,
    val power: ValueStream? = null,
    val cadence: ValueStream? = null,
    val laps: List<TimedLap> = emptyList(),
) {
    val start: Int get() = speed.times.first().value
    val end: Int get() = speed.times.last().value
    val heartRate: ValueStream? = drift?.let { ValueStream(it.times, it.bpm.map { bpm -> bpm.value.toDouble() }) }

    internal val curve: DistanceCurve by lazy {
        distance?.let { DistanceCurve(speed.times, it) } ?: DistanceCurve(speed)
    }
}
