package app.stravadashboard.domain.calendar

import app.stravadashboard.domain.model.Bpm
import app.stravadashboard.domain.model.HrHistogram
import app.stravadashboard.domain.model.HrHistogramResult
import app.stravadashboard.domain.model.HrHistogramStatus
import app.stravadashboard.domain.model.Meters
import app.stravadashboard.domain.model.MetersPerSecond
import app.stravadashboard.domain.model.RunActivity
import app.stravadashboard.domain.model.Seconds
import app.stravadashboard.domain.model.SecondsPerKm
import app.stravadashboard.domain.model.Split
import app.stravadashboard.domain.trainingload.HrZones
import app.stravadashboard.testsupport.run
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// All run data here is invented. Today is Wednesday 2026-12-09 and LTHR is 175 (easy < 153, subT 153-175).
class CalendarBuilderTest {
    private val today = LocalDate.of(2026, 12, 9)
    private val zones = HrZones.of(Bpm(175))

    private fun build(
        runs: List<RunActivity> = emptyList(),
        weeks: Int = 12,
        zones: HrZones? = this.zones,
    ) = CalendarBuilder.build(runs, zones, today, weeks)

    private fun histogram(vararg seconds: Pair<Int, Int>) =
        HrHistogramResult(HrHistogramStatus.COMPUTED, HrHistogram(seconds.toMap()))

    private fun split(
        seconds: Int,
        gas: Double? = null,
        climb: Double? = null,
    ) = Split(1, Meters(1000.0), Seconds(seconds), climb?.let(::Meters), null, gas?.let(::MetersPerSecond))

    private fun TrainingCalendar.week(start: String): CalendarWeek =
        weeks.single {
            it.weekStart ==
                LocalDate.parse(start)
        }

    private fun TrainingCalendar.runsOn(date: String): List<CalendarRun> =
        weeks.flatMap { it.days }.single { it.date == LocalDate.parse(date) }.runs

    @Test
    fun `R2 - next week, current week and 11 past weeks, Monday to Sunday`() {
        val calendar = build()

        assertEquals(13, calendar.weeks.size)
        assertEquals(LocalDate.of(2026, 12, 14) to WeekKind.NEXT, calendar.weeks[0].let { it.weekStart to it.kind })
        assertEquals(LocalDate.of(2026, 12, 7) to WeekKind.CURRENT, calendar.weeks[1].let { it.weekStart to it.kind })
        assertEquals(LocalDate.of(2026, 9, 21), calendar.weeks.last().weekStart)
        assertTrue(calendar.weeks.drop(2).all { it.kind == WeekKind.PAST })
        calendar.weeks.zipWithNext().forEach { (newer, older) ->
            assertEquals(newer.weekStart.minusWeeks(1), older.weekStart)
        }
        calendar.weeks.forEach { week ->
            assertEquals((0L..6L).map { week.weekStart.plusDays(it) }, week.days.map { it.date })
        }
        assertEquals(
            listOf(today),
            calendar.weeks
                .flatMap { it.days }
                .filter { it.isToday }
                .map { it.date },
        )
    }

    @Test
    fun `R2 - DST week has seven dates`() {
        val dstWeek = build().week("2026-10-19")
        assertEquals((19..25).map { LocalDate.of(2026, 10, it) }, dstWeek.days.map { it.date })
    }

    @Test
    fun `R2 - runs bucket by local start date and sort by start`() {
        val calendar =
            build(
                listOf(
                    // Monday 00:30 local is still Sunday in UTC: the local date wins.
                    run(id = 1, startLocal = LocalDateTime.of(2026, 12, 7, 0, 30))
                        .copy(startUtc = Instant.parse("2026-12-06T23:30:00Z")),
                    run(id = 2, startLocal = LocalDateTime.of(2026, 12, 6, 23, 50)),
                    run(id = 3, startLocal = LocalDateTime.of(2026, 12, 8, 18, 0)),
                    run(id = 4, startLocal = LocalDateTime.of(2026, 12, 8, 7, 0)),
                ),
            )

        assertEquals(listOf(1L), calendar.runsOn("2026-12-07").map { it.run.id.value })
        assertEquals(listOf(2L), calendar.runsOn("2026-12-06").map { it.run.id.value })
        assertEquals(
            LocalDate.of(2026, 11, 30),
            calendar.weeks
                .first {
                    2L in
                        it.days.flatMap { d -> d.runs }.map { r -> r.run.id.value }
                }.weekStart,
        )
        assertEquals(listOf(4L, 3L), calendar.runsOn("2026-12-08").map { it.run.id.value })
    }

    @Test
    fun `R2 - weeks capped at the training load window with hasOlder`() {
        assertTrue(build(weeks = 12).hasOlder)

        val all = build(weeks = 27)
        assertEquals(28, all.weeks.size)
        assertEquals(LocalDate.of(2026, 6, 8), all.weeks.last().weekStart)
        assertEquals(false, all.hasOlder)
        assertEquals(all, build(weeks = 52))
    }

    @Test
    fun `R2 - next week has no totals and empty store gives empty weeks`() {
        val calendar = build()
        assertNull(calendar.weeks[0].totals)
        assertTrue(calendar.weeks.flatMap { it.days }.all { it.runs.isEmpty() })

        val empty = requireNotNull(calendar.weeks[2].totals)
        assertEquals(Seconds(0), empty.movingTime)
        assertEquals(Meters(0.0), empty.distance)
        assertEquals(0.0, empty.load)
        assertNull(empty.elevationGain)
        assertNull(empty.zoneMix)
        assertEquals(0.0, empty.fitness)
        assertNull(empty.rampPercent)
        assertEquals(false, empty.rampWarning)
    }

    @Test
    fun `R5 - pace per run`() {
        val tempo = build(listOf(run(date = today, movingSeconds = 3010))).runsOn("2026-12-09").single()
        assertEquals(SecondsPerKm(301), tempo.pace)
        assertNull(build(listOf(run(date = today, laps = null))).runsOn("2026-12-09").single().pace)
    }

    @Test
    fun `R5 - run load and zone seconds use 005 rules`() {
        val counted = run(id = 1, date = today, hrHistogram = histogram(140 to 1800, 160 to 1100, 180 to 110))
        val noAverage = run(id = 2, date = today, heartRate = null, hrHistogram = histogram(140 to 600))
        val pending = run(id = 3, date = today, hrHistogram = null)
        val (first, second, third) = build(listOf(counted, noAverage, pending)).runsOn("2026-12-09")

        assertEquals(72.2, first.load?.let { Math.round(it * 10) / 10.0 })
        assertEquals(ZoneTime(1800, 1100, 110), first.zoneTime)
        assertEquals(listOf(1800, 0, 1100, 0, 0, 110, 0), first.zoneSeconds)
        assertEquals(listOf(null, null, null), listOf(second.load, second.zoneTime, second.zoneSeconds))
        assertEquals(listOf(null, null, null), listOf(third.load, third.zoneTime, third.zoneSeconds))
    }

    @Test
    fun `R5 - GAP from Strava splits, null for Garmin`() {
        val strava = run(id = 1, date = today, splits = listOf(split(300, 3.5), split(320, 3.2), split(0, 4.0)))
        val garmin = run(id = 2, date = today, splits = listOf(split(300), split(320)))
        val (first, second) = build(listOf(strava, garmin)).runsOn("2026-12-09")

        assertEquals(SecondsPerKm(299), first.gap)
        assertNull(second.gap)
    }

    @Test
    fun `R7 - week time, km and elevation, empty week zeros`() {
        val runs =
            listOf(
                run(
                    id = 1,
                    date = LocalDate.of(2026, 12, 7),
                    distanceMeters = 8000.0,
                    movingSeconds = 2520,
                    splits = listOf(split(300, climb = 12.0), split(300, climb = -5.0)),
                ),
                run(
                    id = 2,
                    date = LocalDate.of(2026, 12, 8),
                    distanceMeters = 10_000.0,
                    laps = null,
                    splits = listOf(split(300, climb = 8.0)),
                ),
                run(id = 3, date = LocalDate.of(2026, 12, 9), distanceMeters = 2000.0, movingSeconds = 600),
            )
        val totals = requireNotNull(build(runs).week("2026-12-07").totals)

        assertEquals(Seconds(3120), totals.movingTime)
        assertEquals(Meters(20_000.0), totals.distance)
        assertEquals(Meters(20.0), totals.elevationGain)
    }

    @Test
    fun `R7 - week zone mix from summed zone seconds`() {
        val runs =
            listOf(
                run(id = 1, date = LocalDate.of(2026, 12, 7), hrHistogram = histogram(140 to 4000)),
                run(id = 2, date = LocalDate.of(2026, 12, 8), hrHistogram = histogram(140 to 2000, 160 to 3000)),
            )
        // 6000 easy, 3000 subT, 0 hard: subT is 33 %.
        assertEquals(ZoneMix.THRESHOLD, build(runs).week("2026-12-07").totals?.zoneMix)
    }

    @Test
    fun `R7 - no LTHR gives null loads`() {
        val runs = listOf(run(date = today, hrHistogram = histogram(140 to 1800)))
        val calendar = build(runs, zones = null)
        val totals = requireNotNull(calendar.week("2026-12-07").totals)

        assertEquals(
            listOf(null, null, null, null, null),
            listOf(totals.load, totals.fitness, totals.fatigue, totals.rampPercent, totals.zoneMix),
        )
        assertEquals(false, totals.rampWarning)
        assertEquals(Seconds(3000), totals.movingTime)
        val card = calendar.runsOn("2026-12-09").single()
        assertEquals(listOf(null, null), listOf(card.load, card.zoneTime))
        assertEquals(SecondsPerKm(300), card.pace)
    }
}
