package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.testsupport.Segment
import app.stravadashboard.testsupport.lappedStream
import app.stravadashboard.testsupport.run
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

// All runs and streams here are invented.
class IntervalLayoutTest {
    private val earlier = ComparedRun(run(id = 1, name = "5x6min"), lappedStream(shortThirdRep))
    private val later = ComparedRun(run(id = 2, name = "5x6min"), lappedStream(fullReps))

    private fun layout(
        a: ComparedRun = earlier,
        b: ComparedRun = later,
    ): Intervals.Available = assertIs<Intervals.Available>(IntervalLayout.of(a, b))

    private fun ChartData.seconds() = laps.map { it.start.value to it.end.value }

    /** Every other block is a rep. */
    private fun ChartData.reps() = laps.filterIndexed { i, _ -> i % 2 == 0 }

    @Test
    fun `035 R9 - rep N starts at the same x`() {
        val result = layout()

        assertEquals(
            listOf(0, 360, 480, 840, 960, 1279, 1440, 1800, 1920),
            result.earlier.seconds().map { it.first },
        )
        assertEquals(listOf(0, 480, 960, 1440, 1920), result.later.reps().map { it.start.value })
        assertEquals(result.earlier.reps().map { it.startDistance }, result.later.reps().map { it.startDistance })
        // Nothing from the warm-up or the cool-down: both end with their last rep.
        assertEquals(
            2280,
            result.earlier.points
                .last()
                .time.value,
        )
        assertEquals(
            2280,
            result.later.points
                .last()
                .time.value,
        )
    }

    @Test
    fun `035 R9 - a short rep keeps its own length and the rest counts as recovery`() {
        val third = layout().earlier.laps[4]
        assertEquals(listOf(960, 1279, 319), listOf(third.start, third.end, third.duration).map(Seconds::value))
        assertEquals(250, third.metrics.pace?.value)
        assertEquals(165.0, third.metrics.heartRate)
    }

    @Test
    fun `035 R9 - shorter recovery leaves a gap`() {
        val result = layout()

        // The later run's recovery ends at 450 s; its line breaks until rep 2 at 480 s.
        val around = result.later.points.filter { it.time.value in 440..490 }
        assertEquals(listOf(440, 450, 480, 490), around.map { it.time.value })
        assertEquals(Metrics(), around[2].metrics)
        assertTrue(around.filterIndexed { i, _ -> i != 2 }.all { it.metrics.pace != null })
    }

    @Test
    fun `035 R9 - different rep lengths line up by number`() {
        val eightByThree =
            listOf(Segment(300, 2.5, 130)) + (1..8).flatMap { listOf(Segment(180, 4.4, 172), Segment(120, 2.5, 150)) }
        val result = layout(b = ComparedRun(run(id = 3, name = "8x3min"), lappedStream(eightByThree)))

        val starts = result.later.reps().map { it.start }
        assertEquals(8, starts.size)
        assertEquals(result.earlier.reps().map { it.start }, starts.take(5))
        assertEquals(
            180,
            result.later.laps
                .first()
                .duration.value,
        )
    }

    @Test
    fun `035 R9 - one rep has no recovery`() {
        val single = listOf(Segment(600, 2.5, 130), Segment(2700, 3.6, 168), Segment(300, 2.5, 140))
        val side = ComparedRun(run(id = 4, name = "1x45min"), lappedStream(single))
        assertEquals(listOf(0 to 2700), layout(side, side).earlier.seconds())
    }

    @Test
    fun `035 R9 - reason when intervals are unavailable`() {
        val easy = ComparedRun(run(id = 5, name = "Easy"), lappedStream(fullReps))
        val noStream = ComparedRun(run(id = 6, name = "5x6min"), null)
        val noReps = ComparedRun(run(id = 7, name = "5x6min"), lappedStream(listOf(Segment(1200, 4.0, 170))))

        assertEquals(Intervals.Unavailable(IntervalsReason.NOT_BOTH_WORKOUTS), IntervalLayout.of(easy, noStream))
        assertEquals(Intervals.Unavailable(IntervalsReason.NO_DETAILED_DATA), IntervalLayout.of(noStream, later))
        assertEquals(
            Intervals.Unavailable(IntervalsReason.REPS_NOT_FOUND, noReps.run.id),
            IntervalLayout.of(earlier, noReps),
        )
    }
}
