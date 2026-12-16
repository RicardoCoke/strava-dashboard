package app.stravadashboard.garmin

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.Lap
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.MetersPerSecond
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.ValueStream
import app.stravadashboard.testsupport.FitLap
import app.stravadashboard.testsupport.FitRecord
import app.stravadashboard.testsupport.fitZip
import app.stravadashboard.testsupport.zip
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import org.slf4j.LoggerFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

// All activity data here is invented.
class GarminFitTest {
    private fun parse(bytes: ByteArray): FitData = assertNotNull(GarminFit.parse(bytes))

    @Test
    fun `R4 - laps from FIT lap messages`() {
        val fit =
            parse(
                fitZip(
                    records = listOf(FitRecord(0), FitRecord(1)),
                    laps = listOf(FitLap(359.5f, 1000f, 150), FitLap(90.4f, 200f, null), FitLap(360f, null, 160)),
                ),
            )
        assertEquals(
            listOf(
                Lap(1, Seconds(360), Meters(1000.0), 150.0),
                Lap(2, Seconds(90), Meters(200.0), null),
                Lap(3, Seconds(360), Meters(0.0), 160.0),
            ),
            fit.laps,
        )
    }

    @Test
    fun `R4 - per-km splits from FIT records`() {
        // 2.5 km: 5 m/s for 500 s, then a 10 s stop, with HR 150 for the first km and 160 after.
        val records =
            (0..500).map { s ->
                FitRecord(s, distance = s * 5f, heartRate = if (s <= 200) 150 else 160, altitude = 100f + s / 10f)
            } + FitRecord(510, distance = 2500f, heartRate = 100, altitude = 150f)
        val splits = parse(fitZip(records)).splits

        assertEquals(listOf(1, 2, 3), splits.map { it.index })
        assertEquals(listOf(1000.0, 1000.0, 500.0), splits.map { it.distance.value })
        // The stop doesn't count as moving, and its HR is ignored.
        assertEquals(listOf(200, 200, 100), splits.map { it.movingTime.value })
        assertEquals(listOf(150.0, 160.0, 160.0), splits.map { it.averageHeartRateBpm })
        assertEquals(20.0, assertNotNull(splits.first().elevationDifference).value, 0.01)
        assertNull(splits.first().gradeAdjustedSpeed)
    }

    @Test
    fun `a pause doesn't count, even when the next record is a few metres on`() {
        // 5 m/s for 100 s, a 60 s pause that ends 3 m further on, then 5 m/s for another 100 s.
        val records =
            (0..100).map { FitRecord(it, distance = it * 5f, heartRate = 150) } +
                (160..260).map { FitRecord(it, distance = 503f + (it - 160) * 5f, heartRate = 160) }

        val split = parse(fitZip(records)).splits.single()

        assertEquals(1003.0, split.distance.value)
        assertEquals(200, split.movingTime.value)
        assertEquals(155.0, split.averageHeartRateBpm)
    }

    @Test
    fun `R4 - records without distance give no splits`() {
        assertEquals(emptyList(), parse(fitZip(listOf(FitRecord(0), FitRecord(1)))).splits)
    }

    @Test
    fun `R5 - speed HR and drift streams from FIT records`() {
        val fit =
            parse(
                fitZip(
                    listOf(
                        FitRecord(0, speed = 3.0f, heartRate = 140),
                        FitRecord(1, speed = 3.5f),
                        FitRecord(3, heartRate = 142),
                        FitRecord(4, speed = 4.0f, heartRate = 144),
                    ),
                ),
            )

        val speed = assertNotNull(fit.speedStream())
        assertEquals(listOf(0, 1, 4), speed.times.map { it.value })
        assertEquals(listOf(3.0, 3.5, 4.0), speed.speeds.map { it.value })
        val hr = assertNotNull(fit.heartRateStream())
        assertEquals(listOf(0, 3, 4), hr.times.map { it.value })
        assertEquals(listOf(Bpm(140), Bpm(142), Bpm(144)), hr.bpm)
        val drift = assertNotNull(fit.driftStream())
        assertEquals(listOf(0, 4), drift.times.map { it.value })
        assertEquals(listOf(MetersPerSecond(3.0), MetersPerSecond(4.0)), drift.speeds)
        assertNull(drift.moving)
    }

    @Test
    fun `035 R1 - power, cadence and lap starts from FIT`() {
        val fit =
            parse(
                fitZip(
                    records =
                        listOf(
                            FitRecord(0, distance = 5f, speed = 4f, heartRate = 150, power = 280, cadence = 88),
                            FitRecord(1, distance = 9f, speed = 4f, cadence = 88, fractionalCadence = 0.5f),
                            FitRecord(2, distance = 13f, speed = 4f, heartRate = 152, power = 0),
                        ),
                    laps =
                        listOf(
                            FitLap(900f, 3000f, 140, start = 0),
                            FitLap(360f, 1440f, 165),
                            FitLap(60f, 150f, 150, 1262),
                        ),
                ),
            )
        val stream = assertNotNull(fit.runStream())

        assertEquals(ValueStream(listOf(0, 2).map(::Seconds), listOf(280.0, 0.0)), stream.power)
        assertEquals(ValueStream(listOf(0, 1).map(::Seconds), listOf(176.0, 177.0)), stream.cadence)
        assertEquals(listOf(0.0, 4.0, 8.0), stream.distance?.map { it.value })
        // The second lap has no start time, so it starts where the first ended.
        assertEquals(listOf(0, 900, 1262), stream.laps.map { it.start.value })
        assertEquals(fit.laps, stream.laps.map { it.lap })
    }

    @Test
    fun `035 R1 - Stryd power is used when the standard field is missing`() {
        val both =
            listOf(FitRecord(0, speed = 4f, strydPower = 285), FitRecord(1, speed = 4f, power = 300, strydPower = 290))
        assertEquals(listOf(285.0, 300.0), parse(fitZip(both)).runStream()?.power?.values)
        // A pod that was not connected writes zeros.
        val zeros = (0..5).map { FitRecord(it, speed = 4f, strydPower = 0) }
        assertNull(assertNotNull(parse(fitZip(zeros)).runStream()).power)
    }

    @Test
    fun `035 R1 - missing streams are null, and without speed there is no run stream`() {
        val speedOnly =
            assertNotNull(parse(fitZip(listOf(FitRecord(0, speed = 3f), FitRecord(1, speed = 3f)))).runStream())
        assertEquals(
            listOf(null, null, null, null),
            listOf(speedOnly.drift, speedOnly.distance, speedOnly.power, speedOnly.cadence),
        )
        assertEquals(emptyList(), speedOnly.laps)
        assertNull(parse(fitZip(listOf(FitRecord(0, distance = 0f), FitRecord(1, distance = 5f)))).runStream())
    }

    @Test
    fun `R5 - fewer than two samples is no stream`() {
        val fit = parse(fitZip(listOf(FitRecord(0, speed = 3.0f, heartRate = 140), FitRecord(1))))
        assertNull(fit.speedStream())
        assertNull(fit.heartRateStream())
        assertNull(fit.driftStream())
    }

    @Test
    fun `R5 - positions in FIT are ignored and never logged`() {
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
        root.addAppender(appender)
        val fit =
            try {
                parse(fitZip(listOf(FitRecord(0, distance = 0f, lat = 987_654_321), FitRecord(1, distance = 5f))))
            } finally {
                root.detachAppender(appender)
            }

        // FitSample has no position field; its text shows everything it holds.
        assertFalse("987654321" in fit.toString())
        assertFalse(appender.list.any { "987654321" in it.formattedMessage })
    }

    @Test
    fun `R4 - corrupt file, zip without a fit entry and plain bytes are unreadable`() {
        assertNull(GarminFit.parse(zip("invented.fit", "not a fit file".toByteArray())))
        assertNull(GarminFit.parse(zip("invented.txt", fitZip(listOf(FitRecord(0))))))
        assertNull(GarminFit.parse("not a zip".toByteArray()))
    }
}
