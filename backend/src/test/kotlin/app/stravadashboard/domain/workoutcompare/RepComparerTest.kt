package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.StreamRepPaceFinder
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.MetersPerSecond
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.RunType
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SpeedStream
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.model.roundHalfUpToInt
import app.stravadashboard.testsupport.Segment
import app.stravadashboard.testsupport.intervalStream
import app.stravadashboard.testsupport.lappedStream
import app.stravadashboard.testsupport.laps
import app.stravadashboard.testsupport.run
import app.stravadashboard.testsupport.toRunStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// All runs and streams here are invented. Streams without laps use the fastest windows, as in 025.
class RepComparerTest {
    private val fiveBySix = run(id = 1, name = "5x6min threshold")
    private val eightByThree = run(id = 2, name = "8x3min hills")
    private val fiveByThree = run(id = 3, name = "5x3min")
    private val easy = run(id = 4, name = "Easy")

    private fun reps(
        count: Int,
        seconds: Int,
        speed: Double = 4.0,
        bpm: Int = 170,
    ): RunStream = intervalStream(count, seconds, rep = listOf(Segment(seconds, speed, bpm))).toRunStream()

    private fun compare(
        earlier: Pair<RunActivity, RunStream?>,
        later: Pair<RunActivity, RunStream?>,
    ): CompareTable =
        RepComparer.compare(ComparedRun(earlier.first, earlier.second), ComparedRun(later.first, later.second))

    private fun Metrics.rounded(): Pair<Int?, Int?> = pace?.value to heartRate?.let(::roundHalfUpToInt)

    @Test
    fun `R9 - same count pairs rep N with rep N`() {
        val result = compare(fiveBySix to reps(5, 360), fiveBySix to reps(5, 360, 4.2, 168))

        assertEquals(TableMode.REPS, result.mode)
        assertEquals(5, result.rows.size)
        assertTrue(result.rows.all { it.earlier?.rounded() == (250 to 170) && it.later?.rounded() == (238 to 168) })
        assertNull(result.pieceMinutes)
        assertNull(result.piecesRunId)
    }

    @Test
    fun `R9 - extra reps listed alone, average over each run's own reps`() {
        val later = reps(8, 180, 4.2, 168)
        val result = compare(fiveByThree to reps(5, 180), eightByThree to later)

        assertEquals(8, result.rows.size)
        assertTrue(result.rows.take(5).all { it.earlier != null && it.later != null })
        assertTrue(result.rows.drop(5).all { it.earlier == null && it.later != null })
        assertEquals(StreamRepPaceFinder.find(later.speed, RunType.Workout(8, 3)), result.average?.later?.pace)
    }

    @Test
    fun `R9 - no HR keeps the paces`() {
        val noHr = intervalStream(5, 180).toRunStream(withHr = false)
        val result = compare(fiveByThree to noHr, eightByThree to reps(8, 180))

        assertTrue(result.rows.take(5).all { it.earlier?.rounded() == (250 to null) })
        assertNull(result.average?.earlier?.heartRate)
    }

    @Test
    fun `035 R11 - short rep uses its own time, power and cadence`() {
        val result = compare(fiveBySix to lappedStream(shortThirdRep), fiveBySix to lappedStream(fullReps))

        assertEquals(5, result.rows.size)
        assertEquals(Metrics(assertNotNull(result.rows[2].earlier).pace, 165.0, 280.0, 176.0), result.rows[2].earlier)
        assertEquals(250 to 165, result.rows[2].earlier?.rounded())
        // Of 1759 s in reps, 319 are the third's; all at the same speed.
        assertEquals(250 to 165, result.average?.earlier?.rounded())
    }

    @Test
    fun `R10 - longer reps cut into pieces from the rep start`() {
        val result = compare(fiveBySix to reps(5, 360), eightByThree to reps(8, 180, 4.2, 168))
        val swapped = compare(eightByThree to reps(8, 180), fiveBySix to reps(5, 360))

        assertEquals(TableMode.PIECES, result.mode)
        assertEquals(3, result.pieceMinutes)
        assertEquals(fiveBySix.id, result.piecesRunId)
        assertEquals(fiveBySix.id, swapped.piecesRunId)
        assertEquals(10, result.rows.size)
        assertTrue(result.rows.all { it.earlier?.rounded() == (250 to 170) })
        assertTrue(result.rows.drop(8).all { it.later == null })
        assertTrue(swapped.rows.drop(8).all { it.earlier == null && it.later != null })
        assertEquals(250 to 170, result.average?.earlier?.rounded())
    }

    @Test
    fun `R10 - uneven length gives one piece per rep`() {
        // 5-minute reps: 3 minutes at 4.0 m/s, then 2 at 3.0 m/s; the second part is left over and ignored.
        val longer =
            intervalStream(
                4,
                300,
                rep = listOf(Segment(180, 4.0, 170), Segment(120, 3.0, 175)),
                recovery = Segment(120, 2.0, 140),
            )

        val result = compare(run(id = 5, name = "4x5min") to longer.toRunStream(), run(name = "6x3min") to reps(6, 180))

        assertEquals(6, result.rows.size)
        assertEquals(4, result.rows.count { it.earlier != null })
        assertTrue(result.rows.mapNotNull { it.earlier }.all { it.pace?.value == 250 })
    }

    @Test
    fun `035 R11 - piece ends with the rep`() {
        // Rep 3 was stopped at 5:19: its second piece is 139 s, at the rep's pace and not slowed by the recovery.
        val stopped = compare(fiveBySix to lappedStream(shortThirdRep), eightByThree to reps(8, 180))
        assertEquals(250 to 165, stopped.rows[5].earlier?.rounded())

        // 3x 10-minute reps against 9x3min: a 6:00 stop leaves no third piece, and its row number stays free.
        val tenMinutes =
            listOf(600, 360, 600).flatMap { listOf(Segment(it, 4.0, 165), Segment(120, 2.5, 140)) }
        val missing = compare(run(name = "3x10min") to lappedStream(tenMinutes), run(name = "9x3min") to reps(9, 180))
        assertEquals(listOf(5), missing.rows.indices.filter { missing.rows[it].earlier == null })
    }

    @Test
    fun `035 R11 - one row per km`() {
        val twoAndAHalfKm = lappedStream(listOf(Segment(625, 4.0, 150)))
        val result = compare(easy to twoAndAHalfKm, fiveBySix to twoAndAHalfKm)

        assertEquals(TableMode.KM, result.mode)
        assertEquals(List(3) { 250 to 150 }, result.rows.map { it.earlier?.rounded() })
        assertEquals(280.0, result.average?.earlier?.power)
    }

    @Test
    fun `035 R11 - a pause does not slow its kilometre down`() {
        // 4 m/s throughout, with the watch paused from 100 s to 400 s.
        val times = (0..100) + (400..550)
        val stream =
            RunStream(
                SpeedStream(times.map(::Seconds), times.map { MetersPerSecond(4.0) }),
                distance = times.map { Meters((if (it <= 100) it else it - 300) * 4.0) },
            )
        assertEquals(
            250,
            compare(easy to stream, easy to stream)
                .rows
                .single()
                .earlier
                ?.pace
                ?.value,
        )
    }

    @Test
    fun `035 R11 - table mode per pair`() {
        val tooShort = lappedStream(listOf(Segment(1200, 4.0, 170)))

        fun mode(
            a: Pair<RunActivity, RunStream?>,
            b: Pair<RunActivity, RunStream?>,
        ) = compare(a, b).mode

        assertEquals(TableMode.KM, mode(fiveBySix to reps(5, 360), easy to reps(5, 360)))
        assertEquals(TableMode.KM, mode(fiveBySix to tooShort, fiveBySix to reps(5, 360)))

        // Per-km pairs: stored laps can still give the reps, but not pieces of them.
        val withLaps = fiveBySix.copy(laps = laps(shortThirdRep))
        val eightWithLaps = eightByThree.copy(laps = laps(fullReps))
        assertEquals(TableMode.REPS, mode(withLaps to null, withLaps to null))
        assertEquals(TableMode.KM, mode(withLaps to null, eightWithLaps to null))
        assertEquals(TableMode.KM, mode(withLaps to null, fiveBySix to null))
    }

    @Test
    fun `035 R11 - per-km pair uses the stored laps and splits`() {
        val splits = listOf(Split(1, Meters(1000.0), Seconds(290), averageHeartRateBpm = 155.0))
        val withLaps = fiveBySix.copy(laps = laps(shortThirdRep), splits = splits)

        val reps = compare(withLaps to null, withLaps to null)
        assertEquals(Metrics(assertNotNull(reps.rows[2].earlier).pace, 165.0), reps.rows[2].earlier)
        assertEquals(
            250,
            reps.rows[2]
                .earlier
                ?.pace
                ?.value,
        )

        val km = compare(withLaps to null, easy to null)
        assertEquals(listOf(290 to 155), km.rows.map { it.earlier?.rounded() })
        assertNull(km.rows.single().later)
        assertNull(compare(easy to null, easy to null).average)
    }
}
