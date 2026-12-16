package app.stravadashboard.domain

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HrHistogram
import app.stravadashboard.domain.model.roundHalfUpToInt

/** One zone as the pages show it, e.g. Tempo, 90–94%, 156–164. */
data class HeartRateZone(
    val name: String,
    val percentRange: String,
    val bpmRange: String,
)

/**
 * The seven heart-rate zones the app shows (feature 035), from the lactate threshold. The training load formula keeps
 * its own three ([app.stravadashboard.domain.trainingload.HrZones]).
 */
data class HeartRateZones(
    val lthr: Bpm,
) {
    /** First bpm of Z2 to Z7: the smallest whole bpm at or above its share of the LTHR, in integer maths. */
    private val starts: List<Int> = START_PERCENTS.map { (lthr.value * it + PERCENT - 1) / PERCENT }

    val zones: List<HeartRateZone> =
        NAMES.mapIndexed { i, (name, percentRange) ->
            val from = if (i == 0) 0 else starts[i - 1]
            HeartRateZone(name, percentRange, starts.getOrNull(i)?.let { "$from–${it - 1}" } ?: "$from+")
        }

    /** 0 for Z1 to 6 for Z7. */
    fun indexOf(bpm: Int): Int = starts.count { bpm >= it }

    fun percentOf(bpm: Int): Int = roundHalfUpToInt(bpm * PERCENT.toDouble() / lthr.value)

    /** Seconds in each zone, Z1 first. */
    fun seconds(histogram: HrHistogram): List<Int> {
        val seconds = IntArray(NAMES.size)
        histogram.secondsByBpm.forEach { (bpm, time) -> seconds[indexOf(bpm)] += time }
        return seconds.toList()
    }

    private companion object {
        const val PERCENT = 100
        val START_PERCENTS = listOf(84, 89, 94, 99, 102, 105)
        val NAMES =
            listOf(
                "Recovery" to "0–84%",
                "Aerobic" to "84–89%",
                "Tempo" to "90–94%",
                "SubThreshold" to "95–99%",
                "SuperThreshold" to "100–102%",
                "Aerobic Capacity" to "103–105%",
                "Anaerobic" to "106%+",
            )
    }
}
