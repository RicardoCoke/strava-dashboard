package app.stravadashboard.api

import app.stravadashboard.domain.HeartRateZones
import app.stravadashboard.domain.model.ActivityId
import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SecondsPerKm
import app.stravadashboard.domain.workoutcompare.ChartData
import app.stravadashboard.domain.workoutcompare.Coarse
import app.stravadashboard.domain.workoutcompare.CoarseReason
import app.stravadashboard.domain.workoutcompare.CompareCalculator
import app.stravadashboard.domain.workoutcompare.ComparePoint
import app.stravadashboard.domain.workoutcompare.CompareRow
import app.stravadashboard.domain.workoutcompare.CompareSide
import app.stravadashboard.domain.workoutcompare.CompareTable
import app.stravadashboard.domain.workoutcompare.Intervals
import app.stravadashboard.domain.workoutcompare.IntervalsReason
import app.stravadashboard.domain.workoutcompare.LapBlock
import app.stravadashboard.domain.workoutcompare.Metrics
import app.stravadashboard.domain.workoutcompare.Resolution
import app.stravadashboard.domain.workoutcompare.TableMode
import app.stravadashboard.domain.workoutcompare.WorkoutComparison
import app.stravadashboard.domain.workoutcompare.ZoneShare
import app.stravadashboard.testsupport.TODAY
import app.stravadashboard.testsupport.run
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// All runs here are invented.
class WorkoutCompareMappersTest {
    private val earlier = run(id = 1, date = TODAY.minusDays(14), name = "5x6min")
    private val later = run(id = 2, date = TODAY, name = "8x3min")

    private fun side(
        run: RunActivity,
        chart: ChartData = ChartData(emptyList(), emptyList()),
    ) = CompareSide(run, CompareCalculator.stats(run, null), chart, listOf(ZoneShare(1800, 100)))

    private fun dto(
        table: CompareTable = CompareTable(TableMode.KM, null, emptyList()),
        coarse: Coarse? = null,
        chart: ChartData = ChartData(emptyList(), emptyList()),
        intervals: Intervals = Intervals.Unavailable(IntervalsReason.REPS_NOT_FOUND, ActivityId(1)),
        zones: HeartRateZones? = HeartRateZones(Bpm(175)),
    ) = WorkoutComparison(Resolution.STREAM, coarse, zones, side(earlier, chart), side(later), intervals, table).toDto()

    private fun metrics(
        pace: Int,
        bpm: Double?,
        watts: Double? = null,
        spm: Double? = null,
    ) = Metrics(SecondsPerKm(pace), bpm, watts, spm)

    @Test
    fun `R9 - differences are later minus earlier from the rounded values`() {
        val table =
            CompareTable(
                TableMode.REPS,
                CompareRow(metrics(250, 169.6, 285.4, 177.6), metrics(244, 166.4, 290.5, null)),
                listOf(CompareRow(metrics(252, 168.5), metrics(246, null)), CompareRow(metrics(248, 170.0), null)),
            )

        val json = dto(table).table

        assertEquals("reps", json.mode)
        // 166 − 170 = −4 from the rounded values, not round(166.4 − 169.6) = −3; 291 − 285 = 6 W.
        assertEquals(
            CompareRowDto(
                CompareCellDto(250, 170, 285, 178),
                CompareCellDto(244, 166, 291, null),
                -6,
                -4,
                6,
                null,
            ),
            json.average,
        )
        assertEquals(
            CompareRowDto(
                CompareCellDto(252, 169, null, null),
                CompareCellDto(246, null, null, null),
                -6,
                null,
                null,
                null,
            ),
            json.rows[0],
        )
        assertEquals(CompareRowDto(CompareCellDto(248, 170, null, null), null, null, null, null, null), json.rows[1])
    }

    @Test
    fun `R10 - pieces mode carries the piece length and the cut run`() {
        val json = dto(CompareTable(TableMode.PIECES, null, emptyList(), 3, ActivityId(1))).table
        assertEquals(CompareTableDto("pieces", 3, 1, null, emptyList()), json)
    }

    @Test
    fun `035 R7 - zone and percentage come from the rounded heart rate, null without an LTHR`() {
        val lap =
            LapBlock(
                Meters(2250.4),
                Meters(3690.0),
                Seconds(900),
                Seconds(1260),
                Seconds(360),
                metrics(250, 164.5, 285.0),
            )
        val chart =
            ChartData(listOf(ComparePoint(Meters(40.2), Seconds(10), metrics(250, 150.4, 280.0, 176.0))), listOf(lap))

        val run = dto(chart = chart).runs[0]
        assertEquals(LapBlockDto(2.25, 3.69, 900, 1260, 360, 250, 285, 165, 4, 94), run.laps.single())
        assertEquals(ComparePointDto(0.04, 10, 250, 150, 280, 176), run.points.single())
        assertEquals(listOf(ZoneShareDto(1800, 100)), run.zoneTime)

        val noLthr = dto(chart = chart, zones = null)
        assertNull(noLthr.zones)
        assertEquals(
            listOf(null, null),
            noLthr.runs[0]
                .laps
                .single()
                .let { listOf(it.zone, it.lthrPercent) },
        )
    }

    @Test
    fun `035 R9 - intervals or the reason there are none`() {
        val unavailable = dto()
        assertNull(unavailable.intervals)
        assertEquals(IntervalsUnavailableDto("repsNotFound", 1), unavailable.intervalsUnavailable)

        val empty = ChartData(emptyList(), emptyList())
        val available = dto(intervals = Intervals.Available(empty, empty))
        assertEquals(2, available.intervals?.size)
        assertNull(available.intervalsUnavailable)
    }

    @Test
    fun `R5 - coarse reason codes and retry time`() {
        val until = Instant.parse("2026-11-26T08:15:00Z")

        assertEquals(
            CoarseDto("callLimit", null, "2026-11-26T08:15:00Z"),
            dto(coarse = Coarse(CoarseReason.CALL_LIMIT, retryAfter = until)).coarse,
        )
        assertEquals(
            CoarseDto("noDetailFile", 2, null),
            dto(coarse = Coarse(CoarseReason.NO_DETAIL_FILE, ActivityId(2))).coarse,
        )
        assertEquals("garminUnavailable", dto(coarse = Coarse(CoarseReason.GARMIN_UNAVAILABLE)).coarse?.reason)
    }
}
