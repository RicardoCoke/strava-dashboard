package app.stravadashboard.domain.planbuilder

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PlanBuilderTest {
    private fun messages(draft: PlanDraft): List<String> = PlanBuilder.preview(draft).issues.map { it.message }

    /** E1 with week 1's Wednesday AM replaced by [session]. */
    private fun withSession(session: DraftSession?): PlanDraft =
        E1.copy(weeks = listOf(week(DayOfWeek.WEDNESDAY to day(am = session)), E1_RACE_WEEK))

    private fun slotMessage(session: DraftSession): String? = messages(withSession(session)).singleOrNull()

    private fun wednesdayKm(
        session: DraftSession,
        paces: List<DraftPace> = E1_PACES,
    ): Double? =
        PlanBuilder
            .preview(withSession(session).copy(paces = paces))
            .weeks[0]
            .days[2]
            .amKm
            ?.value

    @Test
    fun `R2 - start date is monday of race week minus weeks`() {
        val cases =
            listOf(
                Triple("2027-04-25", 2, "2027-04-12"),
                Triple("2027-04-25", 16, "2027-01-04"),
                Triple("2027-06-26", 20, "2027-02-08"),
                Triple("2027-04-21", 1, "2027-04-19"),
                Triple("2027-04-25", 30, "2026-09-28"),
            )
        cases.forEach { (race, weeks, start) ->
            assertEquals(LocalDate.parse(start), PlanBuilder.startDate(LocalDate.parse(race), weeks))
        }
        assertEquals(LocalDate.parse("2027-04-12"), PlanBuilder.preview(E1).startDate)
    }

    @Test
    fun `R2 - no race date gives no start date`() {
        val preview = PlanBuilder.preview(E1.copy(raceDate = null))
        assertNull(preview.startDate)
        assertEquals(listOf("Enter the race date."), preview.issues.map { it.message })
    }

    @Test
    fun `R6 - easy needs km or minutes not both`() {
        assertEquals("Enter km or minutes.", slotMessage(easy()))
        assertEquals("Enter km or minutes, not both.", slotMessage(easy(minutes = 50.0, km = 8.0)))
        val issue = PlanBuilder.preview(withSession(easy())).issues.single()
        assertEquals(PlanIssue(1, DayOfWeek.WEDNESDAY, Slot.AM, null, "Enter km or minutes."), issue)
    }

    @Test
    fun `R6 - slot values out of range are issues`() {
        assertEquals("Enter km from 0.01 to 300.", slotMessage(easy(km = 0.004)))
        assertEquals("Enter km from 0.01 to 300.", slotMessage(race(300.01)))
        assertEquals("Enter whole minutes from 1 to 720.", slotMessage(easy(minutes = 50.5)))
        assertEquals("Enter whole minutes from 1 to 720.", slotMessage(cross(SessionType.SWIM, 721.0)))
        assertEquals("Enter the minutes.", slotMessage(cross(SessionType.GYM, null)))
        assertEquals("Enter the reps, like 3 × 10 min.", slotMessage(subt(20.0, null, 10.0)))
        assertEquals("Enter 1 to 50 reps of 1 to 60 whole minutes.", slotMessage(subt(20.0, 51.0, 10.0)))
        assertEquals("Enter 1 to 50 reps of 1 to 60 whole minutes.", slotMessage(subt(20.0, 3.0, 2.5)))
        assertEquals("Enter whole WU/CD minutes from 0 to 180.", slotMessage(subt(181.0, 3.0, 10.0)))
        assertEquals("Enter the race distance in km.", slotMessage(race(null)))
        assertNull(slotMessage(easy(km = 300.0)))
    }

    @Test
    fun `R6 - race must be alone on its day`() {
        val raceWeek = week(DayOfWeek.SUNDAY to day(am = easy(minutes = 20.0), pm = race(42.2)))
        val issues = PlanBuilder.preview(E1.copy(weeks = listOf(E1_WEEK_1, raceWeek))).issues
        assertEquals(
            listOf(PlanIssue(2, DayOfWeek.SUNDAY, Slot.PM, null, "A race must be the only session of its day.")),
            issues,
        )
    }

    @Test
    fun `R6 - fields a type does not use are ignored`() {
        val easyWithWuCd = easy(minutes = 50.0).copy(wuCdMinutes = 25.0)
        val bikeWithKm = cross(SessionType.BIKE, 60.0).copy(km = 10.0)
        assertNull(slotMessage(easyWithWuCd))
        assertNull(slotMessage(bikeWithKm))
        assertEquals(8.33, wednesdayKm(easyWithWuCd))
        assertEquals(0.0, wednesdayKm(bikeWithKm))
    }

    @Test
    fun `R6 - pace rows must be valid`() {
        fun paceMessages(vararg rows: DraftPace) = messages(E1.copy(paces = rows.toList()))
        val easyPace = E1_PACES[0]
        val hm = E1_PACES[1]
        listOf("5.40", "540", "0:00", "1:59", "15:01").forEach {
            assertEquals(
                listOf("Enter paces as m:ss, from 2:00 to 15:00 per km."),
                paceMessages(easyPace.copy(target = it), hm),
            )
        }
        assertEquals(listOf("Enter both ends of the range."), paceMessages(easyPace, hm.copy(max = "")))
        assertEquals(listOf("Put the faster pace first."), paceMessages(easyPace, hm.copy(min = "4:30")))
        val issue = PlanBuilder.preview(E1.copy(paces = listOf(easyPace, hm.copy(min = "4:30")))).issues.single()
        assertEquals("HM", issue.pace)
        // A blank extra row is left out without an issue; a range needs no target.
        assertEquals(emptyList(), paceMessages(easyPace, hm.copy(target = ""), DraftPace("30K", true, "", "", "")))
    }

    @Test
    fun `R6 - easy and hm paces needed only when used`() {
        val needEasy = "Enter the Easy pace: it turns minutes into km."
        val needHm = "Enter the HM pace: it turns SubT reps into km."
        assertEquals(listOf(needEasy, needHm), messages(E1.copy(paces = emptyList())))
        val blankRows = listOf(E1_PACES[0].copy(target = ""), E1_PACES[1].copy(target = "", min = "", max = ""))
        assertEquals(listOf(needEasy, needHm), messages(E1.copy(paces = blankRows)))
        assertEquals(listOf("Easy", "HM"), PlanBuilder.preview(E1.copy(paces = blankRows)).issues.map { it.pace })
        val raceOnly = E1.copy(paces = emptyList(), weeks = listOf(week(DayOfWeek.SUNDAY to day(am = race(10.0)))))
        assertEquals(emptyList(), messages(raceOnly))
        val subtWeek = week(DayOfWeek.MONDAY to day(am = subt(0.0, 3.0, 10.0)))
        assertEquals(listOf(needHm), messages(raceOnly.copy(weeks = listOf(subtWeek, raceOnly.weeks[0]))))
    }

    @Test
    fun `R6 - race must be on the race date and not after it`() {
        val saturdayRace = week(DayOfWeek.SATURDAY to day(am = race(42.2)))
        assertEquals(
            listOf("Add a Race session on Sunday of the race week (the race date)."),
            messages(E1.copy(weeks = listOf(E1_WEEK_1, saturdayRace))),
        )
        val twoRaces = week(DayOfWeek.SATURDAY to day(am = race(5.0)), DayOfWeek.SUNDAY to day(am = race(42.2)))
        assertEquals(
            listOf("Remove the Race session after the race date in the race week."),
            messages(E1.copy(raceDate = LocalDate.of(2027, 4, 24), weeks = listOf(E1_WEEK_1, twoRaces))),
        )
        // A tune-up race in an earlier week is fine.
        val tuneUp = week(DayOfWeek.SUNDAY to day(am = race(10.0)))
        assertEquals(emptyList(), messages(E1.copy(weeks = listOf(tuneUp, E1_RACE_WEEK))))
    }

    @Test
    fun `R6 - issues ordered and csv only without issues`() {
        val badWeek =
            week(DayOfWeek.TUESDAY to day(pm = easy()), DayOfWeek.MONDAY to day(am = cross(SessionType.GYM, null)))
        val badPaces = listOf(E1_PACES[0], E1_PACES[1].copy(min = "4:30"))
        val preview = PlanBuilder.preview(PlanDraft(null, badPaces, listOf(badWeek, E1_RACE_WEEK)))
        assertEquals(
            listOf(
                PlanIssue(null, null, null, null, "Enter the race date."),
                PlanIssue(null, null, null, "HM", "Put the faster pace first."),
                PlanIssue(1, DayOfWeek.MONDAY, Slot.AM, null, "Enter the minutes."),
                PlanIssue(1, DayOfWeek.TUESDAY, Slot.PM, null, "Enter km or minutes."),
            ),
            preview.issues,
        )
        assertNull(preview.csv)
        assertNull(preview.fileName)
        val clean = PlanBuilder.preview(E1)
        assertNotNull(clean.csv)
        assertEquals("training-plan-2027-04-25.csv", clean.fileName)
    }

    @Test
    fun `R7 - minutes convert at the easy pace`() {
        assertEquals(8.33, wednesdayKm(easy(minutes = 50.0)))
        assertEquals(16.67, wednesdayKm(long(100.0)))
        assertEquals(5.0, wednesdayKm(easy(minutes = 30.0)))
    }

    @Test
    fun `R7 - subt km uses hm target or middle of range`() {
        assertEquals(11.23, wednesdayKm(subt(25.0, 3.0, 10.0)))
        val rangeOnly = listOf(E1_PACES[0], DraftPace("HM", true, "", "4:10", "4:22"))
        assertEquals(11.2, wednesdayKm(subt(25.0, 3.0, 10.0), rangeOnly))
        assertEquals(7.06, wednesdayKm(subt(0.0, 3.0, 10.0)))
        assertEquals(7.06, wednesdayKm(subt(null, 3.0, 10.0)))
    }

    @Test
    fun `R7 - km sessions used as written and get minutes at the easy pace`() {
        assertEquals(10.0, wednesdayKm(easy(km = 10.0)))
        assertEquals(8.56, wednesdayKm(easy(km = 8.555)))
        val week = PlanBuilder.preview(withSession(easy(km = 10.0))).weeks[0]
        assertEquals(100.0, week.easyPercent)
        val atFiveThirtyEight = listOf(E1_PACES[0].copy(target = "5:38"), E1_PACES[1])
        val draft = withSession(easy(km = 8.5)).copy(paces = atFiveThirtyEight)
        assertEquals(true, PlanBuilder.preview(draft).csv?.contains("EASY;100,00;0;;0;;48;"))
    }

    @Test
    fun `R7 - race km and cross training zero`() {
        val preview = PlanBuilder.preview(E1)
        assertEquals(
            42.2,
            preview.weeks[1]
                .days[6]
                .amKm
                ?.value,
        )
        assertEquals(
            0.0,
            preview.weeks[0]
                .days[5]
                .pmKm
                ?.value,
        )
        assertNull(preview.weeks[0].days[0].amKm)
    }

    @Test
    fun `R8 - day and week numbers`() {
        val preview = PlanBuilder.preview(E1)
        val week1 = preview.weeks[0]
        assertEquals(listOf(0.0, 11.23, 8.33, 10.0, 8.33, 0.0, 16.67), week1.days.map { it.distance.value })
        assertEquals(54.56, week1.distance.value)
        assertEquals(90.48, week1.easyPercent)
        assertEquals(9.52, week1.subtPercent)
        assertEquals(47.2, preview.weeks[1].distance.value)
        assertEquals(100.0, preview.weeks[1].easyPercent)
        assertEquals(0.0, preview.weeks[1].subtPercent)
    }

    @Test
    fun `R8 - week split from running minutes`() {
        val gymOnly = PlanBuilder.preview(withSession(cross(SessionType.GYM, 40.0))).weeks[0]
        assertEquals(0.0, gymOnly.easyPercent)
        assertEquals(0.0, gymOnly.subtPercent)
    }

    @Test
    fun `R8 - slots with issues count zero`() {
        val wednesday = week(DayOfWeek.WEDNESDAY to day(am = easy(), pm = easy(minutes = 30.0)))
        val week = PlanBuilder.preview(E1.copy(weeks = listOf(wednesday, E1_RACE_WEEK))).weeks[0]
        assertNull(week.days[2].amKm)
        assertEquals(5.0, week.days[2].distance.value)
        assertEquals(5.0, week.distance.value)
    }
}
