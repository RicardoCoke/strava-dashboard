package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.RunType
import app.stravadashboard.testsupport.Segment
import app.stravadashboard.testsupport.lappedStream
import app.stravadashboard.testsupport.laps
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private fun rep(
    seconds: Int = 360,
    speed: Double = 4.0,
    bpm: Int = 165,
) = Segment(seconds, speed, bpm)

private fun easy(
    seconds: Int,
    bpm: Int = 140,
) = Segment(seconds, 2.5, bpm, watts = 180, spm = 168)

/** 5x6min whose third rep was stopped at 5:19 (AC8.2): the laps of the spec's example. */
internal val shortThirdRep: List<Segment> =
    listOf(easy(900), rep(), easy(120), rep(), easy(120), rep(319), easy(161), rep(), easy(120), rep(), easy(600))

/** 5x6min with full reps and 90 s recoveries. */
internal val fullReps: List<Segment> =
    listOf(easy(600)) + (1..5).flatMap { listOf(rep(speed = 4.2, bpm = 168), easy(90)) }

// All laps here are invented.
class RepLapsTest {
    private val fiveBySix = RunType.Workout(5, 6)

    private fun find(
        segments: List<Segment>,
        workout: RunType.Workout = fiveBySix,
        treadmill: Boolean = false,
    ) = RepLaps.find(laps(segments), workout, treadmill)

    @Test
    fun `035 R8 - short third rep is still rep 3`() {
        assertEquals(listOf(1, 3, 5, 7, 9), find(shortThirdRep))
        val spans = RepLaps.spans(lappedStream(shortThirdRep), fiveBySix, treadmill = false)
        assertEquals(Span(1860, 2179), spans?.get(2))
    }

    @Test
    fun `035 R8 - equal recoveries are not reps`() {
        val segments = listOf(easy(600)) + (1..8).flatMap { listOf(rep(180), easy(180)) }
        assertEquals((1..15 step 2).toList(), find(segments, RunType.Workout(8, 3)))
    }

    @Test
    fun `035 R8 - automatic km laps do not fit`() {
        // 1000 m laps of 4:10 to 5:00: long enough for 6-minute and 5-minute reps.
        val kmLaps = (1..12).map { if (it % 2 == 0) Segment(250, 4.0, 165) else Segment(300, 1000.0 / 300, 150) }
        assertNull(find(kmLaps))
        assertNull(find(kmLaps, RunType.Workout(6, 5)))
    }

    @Test
    fun `035 R8 - laps side by side, too few or too uneven do not fit`() {
        assertNull(find(listOf(easy(600), rep(), rep(), easy(60), rep(), easy(60), rep(), easy(60), rep())))
        assertNull(find(listOf(easy(600), rep(), easy(60), rep())))
        val fading = listOf(4.0, 4.0, 4.0, 4.0, 3.3).flatMap { listOf(rep(speed = it), easy(60)) }
        assertNull(find(fading))
        // A treadmill's speed isn't reliable enough to turn laps down for it.
        assertEquals(listOf(0, 2, 4, 6, 8), find(fading, treadmill = true))
    }

    @Test
    fun `035 R8 - treadmill reps are the laps with the highest heart rate`() {
        val segments = listOf(Segment(360, 4.5, 140), easy(60)) + (1..5).flatMap { listOf(rep(), easy(60)) }
        assertEquals(listOf(2, 4, 6, 8, 10), find(segments, treadmill = true))
    }

    @Test
    fun `035 R8 - falls back to windows`() {
        // One lap for the whole run: the reps are the five fastest 6-minute windows.
        val stream = lappedStream(fullReps)
        val oneLap =
            RunStream(
                stream.speed,
                stream.drift,
                stream.distance,
                laps = lappedStream(listOf(Segment(stream.end, 3.0, 150))).laps,
            )
        val spans = RepLaps.spans(oneLap, fiveBySix, treadmill = false)
        // Within a second: the speed changes between two samples.
        assertEquals(listOf(600, 1050, 1500, 1950, 2400), spans?.map { (it.start + 1) / 10 * 10 })
        assertEquals(setOf(360), spans?.map { it.end - it.start }?.toSet())

        val tooShort = lappedStream(listOf(Segment(1200, 4.0, 170)))
        assertNull(RepLaps.spans(tooShort, fiveBySix, treadmill = false))
    }
}
