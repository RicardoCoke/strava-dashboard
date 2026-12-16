package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.SecondsPerKm
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.model.ValueStream
import app.stravadashboard.domain.model.paceOf
import app.stravadashboard.domain.trainingload.HrHistogramBuilder

/** Time-weighted sums over one window: value × seconds and the seconds counted. */
internal data class Sums(
    val weighted: Double = 0.0,
    val seconds: Double = 0.0,
) {
    operator fun plus(other: Sums): Sums = Sums(weighted + other.weighted, seconds + other.seconds)

    val mean: Double? get() = if (seconds > 0.0) weighted / seconds else null

    companion object {
        fun of(
            mean: Double?,
            seconds: Int,
        ): Sums = mean?.let { Sums(it * seconds, seconds.toDouble()) } ?: Sums()

        /**
         * Each sample holds until the next one, clipped to the window; intervals over 30 s are left out. So are zeros,
         * unless [countZero]: no heart rate or cadence is a dropout, while 0 W is real.
         */
        fun of(
            stream: ValueStream?,
            from: Double,
            to: Double,
            countZero: Boolean = false,
        ): Sums {
            val times = stream?.times ?: return Sums()
            val found = times.binarySearchBy(from) { it.value.toDouble() }
            var i = (if (found >= 0) found else -found - 2).coerceAtLeast(0)
            var sums = Sums()
            while (i < times.lastIndex && times[i].value < to) {
                val start = times[i].value.toDouble()
                val end = times[i + 1].value.toDouble()
                val value = stream.values[i]
                val overlap = minOf(end, to) - maxOf(start, from)
                val counts = end - start <= HrHistogramBuilder.MAX_SAMPLE_GAP_SECONDS && (value > 0 || countZero)
                if (counts && overlap > 0) sums += Sums(value * overlap, overlap)
                i++
            }
            return sums
        }
    }
}

/** One stretch of a run (a chart bucket, lap, rep, piece or kilometre), in sums so that stretches can be added up. */
internal data class Effort(
    val seconds: Double,
    val meters: Double,
    val bpm: Sums,
    val watts: Sums = Sums(),
    val spm: Sums = Sums(),
) {
    operator fun plus(other: Effort): Effort =
        Effort(seconds + other.seconds, meters + other.meters, bpm + other.bpm, watts + other.watts, spm + other.spm)

    private val pace: SecondsPerKm? get() = if (seconds > 0 && meters > 0) paceOf(seconds, meters) else null

    val metrics: Metrics get() = Metrics(pace, bpm.mean, watts.mean, spm.mean)

    companion object {
        fun of(
            stream: RunStream,
            from: Double,
            to: Double,
        ): Effort =
            Effort(
                seconds = to - from,
                meters = stream.curve.at(to) - stream.curve.at(from),
                bpm = Sums.of(stream.heartRate, from, to),
                watts = Sums.of(stream.power, from, to, countZero = true),
                spm = Sums.of(stream.cadence, from, to),
            )

        fun of(lap: Lap): Effort =
            Effort(
                lap.elapsed.value.toDouble(),
                lap.distance.value,
                Sums.of(lap.averageHeartRateBpm, lap.elapsed.value),
            )

        fun of(split: Split): Effort =
            Effort(
                split.movingTime.value.toDouble(),
                split.distance.value,
                Sums.of(split.averageHeartRateBpm, split.movingTime.value),
            )
    }
}
