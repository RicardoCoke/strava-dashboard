package app.stravadashboard.domain.planbuilder

import app.stravadashboard.domain.model.SecondsPerKm
import app.stravadashboard.domain.trainingplan.BuildCalendarBuilder
import app.stravadashboard.domain.trainingplan.TargetPace
import app.stravadashboard.testsupport.parsePlan
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The CSV the builder writes, and the round trip through the real 004 parser and calendar (027 R10). */
class PlanCsvWriterTest {
    private fun csv(draft: PlanDraft): String = assertNotNull(PlanBuilder.preview(draft).csv, "draft should be clean")

    private val e1Csv =
        """
        EASY PACE;HM PACE (min-max);
        0:06:00;0:04:10;0:04:20
        ;0:04:15;
        ;;;;;;;;;;;;;;;
        WEEK 1;;MONDAY;;TUESDAY (hilly route);;WEDNESDAY;;THURSDAY;;FRIDAY;;SATURDAY;;SUNDAY (long run);
        ;;;;;;;;;;;;;;;
        ;;;;;25' WU/CD + 3x10' subT;;50' easy;;10 km easy;;AM 50' easy | PM Gym 40';;AM | PM Bike 60';;100' easy
        EASY;90,48;0;;25;;50;;60;;90;;60;;100;
        SUBT;9,52;0;;30;;0;;0;;0;;0;;0;
        VOLUME [km];54,56;0,00;;11,23;;8,33;;10,00;;8,33;;0,00;;16,67;
        ;;;;;;;;;;;;;;;
        RACE WEEK;;MONDAY;;TUESDAY;;WEDNESDAY;;THURSDAY;;FRIDAY;;SATURDAY;;SUNDAY;
        ;;;;;;;;;;;;;;RACE 42,2K;
        ;;;;;;;30' easy;;;;;;;;
        EASY;100,00;0;;0;;30;;0;;0;;0;;0;
        SUBT;0,00;0;;0;;0;;0;;0;;0;;0;
        VOLUME [km];47,20;0,00;;0,00;;5,00;;0,00;;0,00;;0,00;;42,20;
        ;;;;;;;;;;;;;;;
        """.trimIndent() + "\n"

    @Test
    fun `R10 - example draft gives the exact csv`() {
        assertEquals(e1Csv, csv(E1))
    }

    @Test
    fun `R10 - no paces starts with week 1`() {
        val draft = E1.copy(paces = emptyList(), weeks = listOf(week(DayOfWeek.SUNDAY to day(am = race(5.0)))))
        assertTrue(csv(draft).startsWith("RACE WEEK;;MONDAY;;"))
        assertTrue(csv(draft).contains("\n;;;;;;;;;;;;;;RACE 5K;\n"))
    }

    @Test
    fun `R10 - pace header layout`() {
        val paces = E1_PACES + listOf(DraftPace("30K", true, "", "4:15", "4:22"), DraftPace("15K", false, "", "", ""))
        val header = csv(E1.copy(paces = paces)).lines().take(3)
        assertEquals(
            listOf(
                "EASY PACE;HM PACE (min-max);;30K PACE (min-max);",
                "0:06:00;0:04:10;0:04:20;0:04:15;0:04:22",
                ";0:04:15;;;",
            ),
            header,
        )
    }

    @Test
    fun `R10 - day text and two-a-days`() {
        val texts =
            week(
                DayOfWeek.MONDAY to day(am = easy(km = 8.5)),
                DayOfWeek.TUESDAY to day(am = subt(0.0, 3.0, 10.0)),
                DayOfWeek.WEDNESDAY to day(am = cross(SessionType.SWIM, 45.0)),
                DayOfWeek.THURSDAY to day(am = long(90.0), pm = cross(SessionType.GYM, 30.0)),
            )
        val sessions = parsePlan(csv(E1.copy(weeks = listOf(texts, E1_RACE_WEEK)))).weeks[0].days.map { it.session }
        assertEquals(
            listOf("8,5 km easy", "3x10' subT", "Swim 45'", "AM 90' easy | PM Gym 30'", "Rest", "Rest", "Rest"),
            sessions,
        )
    }

    @Test
    fun `R10 - quotes cells with semicolons or quotes`() {
        val note = "5x6' \"fast\"; hills"
        val draft = E1.copy(weeks = listOf(week(DayOfWeek.TUESDAY to day(note = note)), E1_RACE_WEEK))
        assertTrue(csv(draft).contains(";\"TUESDAY (5x6' \"\"fast\"\"; hills)\";"))
    }

    @Test
    fun `R10 - week labels for 1 and 30 weeks`() {
        val labels = { draft: PlanDraft -> parsePlan(csv(draft)).weeks.map { it.label } }
        assertEquals(listOf("RACE WEEK"), labels(E1.copy(weeks = listOf(E1_RACE_WEEK))))
        val thirty = labels(E1.copy(weeks = List(29) { week() } + E1_RACE_WEEK))
        assertEquals((1..29).map { "WEEK $it" } + "RACE WEEK", thirty)
    }

    @Test
    fun `R10 - written plan loads in the calendar`() {
        val plan = parsePlan(csv(E1))
        assertEquals(listOf("WEEK 1", "RACE WEEK"), plan.weeks.map { it.label })
        val pace = { s: Int -> SecondsPerKm(s) }
        val easyPace = TargetPace("easy", "Easy", pace(360), null, null)
        assertEquals(listOf(easyPace, TargetPace("hm", "HM", pace(255), pace(250), pace(260))), plan.paces)
        val week1 = plan.weeks[0]
        assertEquals(54.56, week1.distance.value)
        assertEquals(90.48, week1.easyPercent)
        assertEquals(9.52, week1.subtPercent)
        val days =
            week1.days.map { listOf(it.session, it.note, it.easyMinutes, it.subtMinutes, it.distance.value, it.isRest) }
        assertEquals(
            listOf(
                listOf("Rest", null, 0, 0, 0.0, true),
                listOf("25' WU/CD + 3x10' subT", "hilly route", 25, 30, 11.23, false),
                listOf("50' easy", null, 50, 0, 8.33, false),
                listOf("10 km easy", null, 60, 0, 10.0, false),
                listOf("AM 50' easy | PM Gym 40'", null, 90, 0, 8.33, false),
                listOf("AM | PM Bike 60'", null, 60, 0, 0.0, false),
                listOf("100' easy", "long run", 100, 0, 16.67, false),
            ),
            days,
        )
        val raceWeek = plan.weeks[1].days
        assertEquals("RACE 42,2K", raceWeek[6].session)
        assertEquals(true, raceWeek[6].race?.isMarathon)
        assertEquals(42.2, raceWeek[6].distance.value)
        assertEquals("30' easy", raceWeek[2].session)
        assertEquals(5.0, raceWeek[2].distance.value)
        assertTrue(raceWeek.filterIndexed { i, _ -> i != 2 && i != 6 }.all { it.isRest })
        val calendar = BuildCalendarBuilder.build(plan, LocalDate.of(2027, 4, 12), LocalDate.of(2027, 4, 1))
        assertEquals(LocalDate.of(2027, 4, 25), calendar.endDate)
        assertEquals(LocalDate.of(2027, 4, 25), calendar.raceDate)
    }

    @Test
    fun `R10 - saturday race is race day`() {
        val raceWeek = week(DayOfWeek.SATURDAY to day(am = race(226.0)))
        val draft = PlanDraft(LocalDate.of(2027, 6, 26), E1_PACES, listOf(E1_WEEK_1, raceWeek))
        val text = csv(draft)
        assertTrue(text.contains("\n;;;;;;;;;;;;RACE 226K;;;\n"))
        val plan = parsePlan(text)
        val start = PlanBuilder.preview(draft).startDate
        assertEquals(LocalDate.of(2027, 6, 14), start)
        val calendar = BuildCalendarBuilder.build(plan, LocalDate.of(2027, 6, 14), LocalDate.of(2027, 6, 1))
        assertEquals(LocalDate.of(2027, 6, 26), calendar.raceDate)
        assertEquals(
            "226K race",
            plan.weeks[1]
                .days[5]
                .race
                ?.label,
        )
        assertTrue(plan.weeks[1].days[6].isRest)
    }

    @Test
    fun `R10 - notes round trip`() {
        val notes = listOf("5x6' \"fast\"; hills", "Ribeira à noite")
        val draft =
            E1.copy(
                weeks =
                    listOf(
                        week(DayOfWeek.MONDAY to day(note = notes[0]), DayOfWeek.FRIDAY to day(note = notes[1])),
                        E1_RACE_WEEK,
                    ),
            )
        val days = parsePlan(csv(draft)).weeks[0].days
        assertEquals(notes, listOf(days[0].note, days[4].note))
    }
}
