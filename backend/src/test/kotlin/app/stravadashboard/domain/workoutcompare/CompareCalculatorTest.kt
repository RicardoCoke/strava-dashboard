package app.stravadashboard.domain.workoutcompare

import app.stravadashboard.domain.HeartRateZones
import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.DriftStream
import app.stravadashboard.domain.model.HrDriftResult
import app.stravadashboard.domain.model.HrDriftStatus
import app.stravadashboard.domain.model.HrHistogram
import app.stravadashboard.domain.model.HrHistogramResult
import app.stravadashboard.domain.model.HrHistogramStatus
import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.MetersPerSecond
import app.stravadashboard.domain.model.RunStream
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SecondsPerKm
import app.stravadashboard.domain.model.SpeedStream
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.model.ValueStream
import app.stravadashboard.testsupport.Segment
import app.stravadashboard.testsupport.driftStream
import app.stravadashboard.testsupport.lappedStream
import app.stravadashboard.testsupport.run
import app.stravadashboard.testsupport.toRunStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// All runs and streams here are invented.
class CompareCalculatorTest {
    private fun split(
        index: Int,
        meters: Double,
        seconds: Int,
        bpm: Double?,
        elevation: Double? = null,
    ) = Split(index, Meters(meters), Seconds(seconds), elevation?.let(::Meters), bpm)

    @Test
    fun `R6 - stream points in 10 second buckets`() {
        // 0..60 s at 4.0 m/s and 150 bpm.
        val points = CompareCalculator.streamPoints(driftStream(Segment(61, 4.0, 150)).toRunStream())

        assertEquals(6, points.size)
        assertEquals(ComparePoint(Meters(40.0), Seconds(10), Metrics(SecondsPerKm(250), 150.0)), points.first())
        assertEquals(ComparePoint(Meters(240.0), Seconds(60), Metrics(SecondsPerKm(250), 150.0)), points.last())
    }

    @Test
    fun `R6 - gaps for empty buckets and slow pace`() {
        // A watch pause from 20 s to 50 s, then a walk at 1.5 m/s (11:07 /km).
        val stream =
            DriftStream(
                times = (0..20).map(::Seconds) + (50..80).map(::Seconds),
                speeds = List(21) { MetersPerSecond(4.0) } + List(31) { MetersPerSecond(1.5) },
                bpm = List(52) { Bpm(150) },
                moving = null,
            ).toRunStream()

        val points = CompareCalculator.streamPoints(stream)

        assertEquals(SecondsPerKm(250), points[1].metrics.pace)
        assertNull(points[3].metrics.pace) // 30–40 s holds no sample
        assertNull(points[3].metrics.heartRate)
        assertNull(points[6].metrics.pace) // 60–70 s is walking, slower than 10:00 /km
        assertEquals(150.0, points[6].metrics.heartRate)
    }

    @Test
    fun `R6 - time weighted HR skips long gaps`() {
        val drift =
            DriftStream(
                times = listOf(0, 10, 15, 60, 70).map(::Seconds),
                speeds = List(5) { MetersPerSecond(3.0) },
                bpm = listOf(140, 160, 0, 150, 150).map(::Bpm),
                moving = null,
            )

        fun averageBpm(
            stream: DriftStream?,
            from: Double,
            to: Double,
        ) = Sums.of(stream?.toRunStream()?.heartRate, from, to).mean

        // 0–10 s at 140 and 10–15 s at 160; 15–60 s is a 45 s gap; 60–70 s at 150.
        assertEquals((140.0 * 10 + 160 * 5 + 150 * 10) / 25, averageBpm(drift, 0.0, 70.0))
        assertEquals(150.0, averageBpm(drift, 5.0, 15.0))
        assertNull(averageBpm(drift, 20.0, 50.0))
        assertNull(averageBpm(null, 0.0, 70.0))
        // A 0 bpm dropout inside a short interval is skipped on its own: 5 s at 140, not (5 × 140 + 5 × 0) / 10.
        val dropout =
            DriftStream(
                times = listOf(0, 5, 10).map(::Seconds),
                speeds = List(3) { MetersPerSecond(3.0) },
                bpm = listOf(140, 0, 160).map(::Bpm),
                moving = null,
            )
        assertEquals(140.0, averageBpm(dropout, 0.0, 10.0))
    }

    @Test
    fun `035 R2 - points carry power and cadence`() {
        val stream = lappedStream(listOf(Segment(60, 4.0, 150, watts = 280, spm = 176)))
        assertEquals(
            ComparePoint(Meters(40.0), Seconds(10), Metrics(SecondsPerKm(250), 150.0, 280.0, 176.0)),
            CompareCalculator.streamPoints(stream).first(),
        )
        // 0 W is real, e.g. standing still; a cadence of 0 is a dropout.
        val zeros = ValueStream(listOf(0, 5, 10).map(::Seconds), listOf(0.0, 200.0, 200.0))
        assertEquals(100.0, Sums.of(zeros, 0.0, 10.0, countZero = true).mean)
        assertEquals(200.0, Sums.of(zeros, 0.0, 10.0).mean)
    }

    @Test
    fun `035 R2 - positions use the file's own distance`() {
        val speeds = driftStream(Segment(11, 4.0, 150))
        val stream = RunStream(SpeedStream(speeds.times, speeds.speeds), distance = (0..10).map { Meters(it * 5.0) })
        val point = CompareCalculator.streamPoints(stream).single()
        assertEquals(Meters(50.0), point.distance)
        assertEquals(SecondsPerKm(200), point.metrics.pace)
    }

    @Test
    fun `035 R7 - lap blocks from file laps`() {
        val stream = lappedStream(listOf(Segment(900, 2.5, 140, watts = 200), Segment(360, 4.0, 165, watts = 285)))
        assertEquals(
            LapBlock(
                Meters(2250.0),
                Meters(3690.0),
                Seconds(900),
                Seconds(1260),
                Seconds(360),
                Metrics(SecondsPerKm(250), 165.0, 285.0, 176.0),
            ),
            CompareCalculator.streamLaps(stream).last(),
        )
    }

    @Test
    fun `035 R7 - lap blocks from stored laps`() {
        val points = CompareCalculator.splitPoints(listOf(split(1, 1000.0, 300, 150.0), split(2, 500.0, 150, 160.0)))
        val laps =
            listOf(
                Lap(1, Seconds(240), Meters(800.0), 148.0),
                Lap(2, Seconds(0), Meters(0.0)),
                Lap(3, Seconds(230), Meters(750.0)),
            )
        val blocks = CompareCalculator.storedLaps(laps, points)

        // The second lap has no length, and the last one is clipped to the 1.5 km the splits cover.
        assertEquals(
            listOf(0.0 to 800.0, 800.0 to 1500.0),
            blocks.map { it.startDistance.value to it.endDistance.value },
        )
        assertEquals(listOf(0 to 240, 240 to 450), blocks.map { it.start.value to it.end.value })
        assertEquals(Metrics(SecondsPerKm(300), 148.0), blocks.first().metrics)
        assertEquals(emptyList(), CompareCalculator.storedLaps(laps, emptyList()))
        assertEquals(emptyList(), CompareCalculator.storedLaps(null, points))
    }

    @Test
    fun `035 R14 - time per zone adds up to 100 percent`() {
        fun histogram(vararg seconds: Pair<Int, Int>) =
            HrHistogramResult(HrHistogramStatus.COMPUTED, HrHistogram(mapOf(*seconds)))
        val zones = HeartRateZones(Bpm(175))
        val run = run(hrHistogram = histogram(140 to 1800, 150 to 600, 160 to 300, 170 to 240, 176 to 60))

        val time = CompareCalculator.zoneTime(run, zones)
        assertEquals(listOf(1800, 600, 300, 240, 60, 0, 0), time?.map { it.seconds })
        assertEquals(listOf(60, 20, 10, 8, 2, 0, 0), time?.map { it.percent })
        val thirds = run(hrHistogram = histogram(140 to 100, 150 to 100, 160 to 100))
        assertEquals(100, CompareCalculator.zoneTime(thirds, zones)?.sumOf { it.percent })
        assertNull(CompareCalculator.zoneTime(run, null))
        assertNull(CompareCalculator.zoneTime(run(hrHistogram = histogram()), zones))
        assertNull(CompareCalculator.zoneTime(run(hrHistogram = null), zones))
    }

    @Test
    fun `R6 - split points are cumulative`() {
        val points =
            CompareCalculator.splitPoints(
                listOf(split(1, 1000.0, 290, 155.6), split(0, 1000.0, 300, 150.4), split(2, 400.0, 118, null)),
            )

        assertEquals(
            listOf(
                ComparePoint(Meters(1000.0), Seconds(300), Metrics(SecondsPerKm(300), 150.4)),
                ComparePoint(Meters(2000.0), Seconds(590), Metrics(SecondsPerKm(290), 155.6)),
                ComparePoint(Meters(2400.0), Seconds(708), Metrics(SecondsPerKm(295), null)),
            ),
            points,
        )
    }

    @Test
    fun `R6 - no splits gives no points`() {
        assertEquals(emptyList(), CompareCalculator.splitPoints(null))
        assertEquals(emptyList(), CompareCalculator.splitPoints(emptyList()))
    }

    @Test
    fun `R8 - stats definitions and rounding`() {
        val splits =
            listOf(
                split(0, 1000.0, 300, null, 12.4),
                split(1, 1000.0, 300, null, -8.0),
                split(2, 1000.0, 300, null, 5.3),
            )
        val stats =
            CompareCalculator.stats(
                run(distanceMeters = 10_000.0, movingSeconds = 3000, heartRate = 149.6, splits = splits),
                null,
            )

        assertEquals(SecondsPerKm(300), stats.pace)
        assertEquals(149.6, stats.averageHeartRateBpm)
        assertEquals(17.7, stats.elevationGain?.value?.let { Math.round(it * 10) / 10.0 })
        assertEquals(1.337, stats.efficiency?.let { Math.round(it * 1000) / 1000.0 })
    }

    @Test
    fun `R8 - nulls for missing HR, time or elevation`() {
        val noHr = CompareCalculator.stats(run(heartRate = null), null)
        val noTime = CompareCalculator.stats(run(movingSeconds = 0), null)
        val noDistance = CompareCalculator.stats(run(distanceMeters = 0.0), null)

        assertNull(noHr.averageHeartRateBpm)
        assertNull(noHr.efficiency)
        assertNull(noTime.pace)
        assertNull(noTime.efficiency)
        assertNull(noDistance.pace)
        // The list rows use the same rule (AC2.3).
        assertNull(CompareCalculator.averagePace(run(movingSeconds = 0)))
        assertNull(CompareCalculator.averagePace(run(distanceMeters = 0.0)))
        assertNull(CompareCalculator.averagePace(run(laps = null)))
        assertEquals(
            SecondsPerKm(292),
            CompareCalculator.averagePace(run(distanceMeters = 10_400.0, movingSeconds = 3036)),
        )
        assertNull(noHr.elevationGain) // no splits
        assertNull(CompareCalculator.stats(run(splits = listOf(split(0, 1000.0, 300, null))), null).elevationGain)
    }

    @Test
    fun `R8 - drift from stored value or stream`() {
        val stored = run(hrDrift = HrDriftResult(HrDriftStatus.COMPUTED, 3.84))
        val short = driftStream(Segment(45 * 60, 3.0, 150))
        val long = driftStream(Segment(40 * 60, 3.0, 140), Segment(40 * 60, 3.0, 150))

        assertEquals(3.84, CompareCalculator.stats(stored, short).driftPct)
        assertNull(CompareCalculator.stats(run(), short).driftPct) // 45 minutes is TOO_SHORT
        assertEquals(6.7, CompareCalculator.stats(run(), long).driftPct?.let { Math.round(it * 10) / 10.0 })
    }
}
