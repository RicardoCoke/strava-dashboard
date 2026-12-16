package app.stravadashboard.domain

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HrHistogram
import app.stravadashboard.domain.model.HrHistogramResult
import app.stravadashboard.domain.model.HrHistogramStatus
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.testsupport.TODAY
import app.stravadashboard.testsupport.run
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals

// Invented runs; with LTHR 175, 140 bpm is Z1, 160 is Z3 and 180 is Z6.
class WeeklyZoneSplitTest {
    private val zones = HeartRateZones(Bpm(175))

    private fun hr(vararg secondsByBpm: Pair<Int, Int>) =
        HrHistogramResult(HrHistogramStatus.COMPUTED, HrHistogram(mapOf(*secondsByBpm)))

    private fun km(
        km: Double,
        histogram: HrHistogramResult?,
        id: Long = 1,
        heartRate: Double? = 145.0,
    ): RunActivity = run(id = id, distanceMeters = km * 1000, heartRate = heartRate, hrHistogram = histogram)

    /** The km, then the percents, of Z1, Z3, Z6 and no HR; the other zones are 0. */
    @Suppress("LongParameterList")
    private fun z136(
        z1: Double,
        z3: Double,
        z6: Double,
        noHr: Double,
        p1: Int,
        p3: Int,
        p6: Int,
        pNoHr: Int,
    ) = WeekZoneSplit(listOf(z1, 0.0, z3, 0.0, 0.0, z6, 0.0), noHr, listOf(p1, 0, p3, 0, 0, p6, 0), pNoHr)

    private fun split(vararg runs: RunActivity): WeekZoneSplit? =
        WeeklyDistance.compute(runs.toList(), TODAY, zones).last().zoneSplit

    @Test
    fun `030 R1 - a 40 km week with 80 percent easy time shows 32 km easy`() {
        val a = km(30.0, hr(140 to 2400, 160 to 600))
        val b = km(10.0, hr(140 to 2400, 180 to 600), id = 2)
        assertEquals(z136(32.0, 6.0, 2.0, 0.0, 80, 15, 5, 0), split(a, b))
    }

    @Test
    fun `030 R1 - each run is split by its own time share`() {
        val easyHour = km(10.0, hr(140 to 3600))
        val hardHalfHour = km(10.0, hr(180 to 1800), id = 2)
        assertEquals(z136(10.0, 0.0, 10.0, 0.0, 50, 0, 50, 0), split(easyHour, hardHalfHour))
    }

    @Test
    fun `035 R15 - weekly km per zone`() {
        val run = km(8.0, hr(146 to 60, 147 to 60, 156 to 60, 165 to 60, 174 to 60, 179 to 60, 184 to 120))
        assertEquals(
            WeekZoneSplit(listOf(1.0, 1.0, 1.0, 1.0, 1.0, 1.0, 2.0), 0.0, listOf(13, 13, 13, 12, 12, 12, 25), 0),
            split(run),
        )
    }

    @Test
    fun `030 R1 - partial heart rate splits the whole run by the time with heart rate`() {
        // 3000 s moving time (the builder's default), only 1500 s of it with heart rate.
        assertEquals(z136(10.0, 0.0, 0.0, 0.0, 100, 0, 0, 0), split(km(10.0, hr(140 to 1500))))
    }

    @Test
    fun `030 R2 - runs without usable heart rate count wholly as no HR`() {
        val runs =
            arrayOf(
                km(5.0, null, id = 1, heartRate = null),
                km(6.0, null, id = 2),
                km(7.0, HrHistogramResult(HrHistogramStatus.UNAVAILABLE, null), id = 3),
                km(8.0, hr(), id = 4),
            )
        assertEquals(z136(0.0, 0.0, 0.0, 26.0, 0, 0, 0, 100), split(*runs))
    }

    @Test
    fun `030 R2 - histogram without average heart rate is no HR like training load`() {
        assertEquals(10.0, split(km(10.0, hr(140 to 3000), heartRate = null))?.noHrKm)
    }

    @Test
    fun `030 R2 - a week recolours once its heart rate has imported`() {
        assertEquals(10.0, split(km(10.0, null))?.noHrKm)
        assertEquals(z136(10.0, 0.0, 0.0, 0.0, 100, 0, 0, 0), split(km(10.0, hr(140 to 3000))))
    }

    @Test
    fun `030 R3 - largest remainder keeps segments equal to the week total`() {
        val run = km(10.0, hr(140 to 1000, 160 to 1000, 180 to 1000))
        assertEquals(z136(3.4, 3.3, 3.3, 0.0, 34, 33, 33, 0), split(run))
    }

    @Test
    fun `030 R3 - percents add up to 100 with no HR included`() {
        val withHr = km(10.0, hr(140 to 2400, 160 to 600))
        val withoutHr = km(4.0, null, id = 2, heartRate = null)
        assertEquals(z136(8.0, 2.0, 0.0, 4.0, 57, 14, 0, 29), split(withHr, withoutHr))
    }

    @Test
    fun `030 R3 - totals and run counts are unchanged by the split`() {
        val awkward = hr(140 to 1000, 160 to 700, 180 to 333)
        val runs =
            listOf(7_333.0, 12_345.0, 5_055.0, 21_097.5, 3_210.0).mapIndexed { i, meters ->
                run(id = i + 1L, date = TODAY.minusDays(i * 4L), distanceMeters = meters, hrHistogram = awkward)
            } + run(id = 9, distanceMeters = 4_444.0, heartRate = null)

        val zoned = WeeklyDistance.compute(runs, TODAY, zones)

        assertEquals(WeeklyDistance.compute(runs, TODAY), zoned.map { it.copy(zoneSplit = null) })
        zoned.forEach { week ->
            val split = requireNotNull(week.zoneSplit)
            val segments = split.zoneKm + split.noHrKm
            val tenths = segments.sumOf { (it * 10).roundToInt() }
            assertEquals((week.distanceKm * 10).roundToInt(), tenths, "km of ${week.weekStart}")
            val percents = split.zonePercents.sum() + split.noHrPercent
            assertEquals(if (week.distanceKm == 0.0) 0 else 100, percents, "percents of ${week.weekStart}")
        }
    }

    @Test
    fun `030 R3 - empty week has an all zero split`() {
        assertEquals(z136(0.0, 0.0, 0.0, 0.0, 0, 0, 0, 0), split())
    }
}
