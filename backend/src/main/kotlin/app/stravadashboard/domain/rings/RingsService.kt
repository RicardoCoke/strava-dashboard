package app.stravadashboard.domain.rings

import app.stravadashboard.domain.ports.RingDayRepository
import app.stravadashboard.domain.ports.SickDayRepository
import app.stravadashboard.domain.ports.WellnessRepository
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** Today's rings, their history and the sick-day answers, from the local cache only (020 R7, 023 R5, 026). */
class RingsService(
    private val configured: Boolean,
    private val wellness: WellnessRepository,
    private val rings: RingDayRepository,
    private val sickDays: SickDayRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    suspend fun get(): RingsView {
        val today = today()
        if (!configured) return RingsView(today, null, null, null)
        // Recovery's 30-day baseline needs each of those days' own 30-day baselines.
        val from = today.minusDays(2 * RingsPolicy.BASELINE_DAYS + 1)
        return RingsCalculator(wellness.findBetween(from, today), rings.findBetween(from, today)).build(today)
    }

    /** The last [days] days, oldest first and today last, with their sick marks (023 R5, 026 R3). */
    suspend fun history(days: Int): RingsHistory {
        val today = today()
        val first = today.minusDays(days - 1L)
        if (!configured) return RingsHistory(RingsCalculator(emptyList(), emptyMap()).history(first, today), null)
        val calc = calculator(first, today)
        val answers = sickDays.findBetween(first, today)
        return RingsHistory(
            days =
                calc.history(first, today).map {
                    it.copy(sick = SickDays.mark(calc.looksSick(it.date), answers[it.date]))
                },
            sickPromptDate = SickDays.promptDate(today, calc::looksSick, answers),
        )
    }

    /** Stores [answer] for the day being asked about only; a Yes also covers the run before it (026 R4). */
    suspend fun answerSick(
        date: LocalDate,
        answer: SickAnswer,
    ): Boolean {
        if (!configured) return false
        val today = today()
        val first = today.minusDays(RingsPolicy.SICK_RUN_DAYS - 1)
        val calc = calculator(first, today)
        val answers = sickDays.findBetween(first, today)
        val asked = SickDays.promptDate(today, calc::looksSick, answers) == date
        val saved = asked && sickDays.insertIfAbsent(date, answer)
        if (saved && answer == SickAnswer.YES) {
            SickDays.runBefore(date, first, calc::looksSick, answers).forEach { sickDays.insertIfAbsent(it, answer) }
        }
        return saved
    }

    private fun today(): LocalDate = LocalDate.now(clock.withZone(zone))

    // The first day needs 30 days of HRV / resting-HR baseline and 3 nights of sleep debt before it.
    private suspend fun calculator(
        first: LocalDate,
        today: LocalDate,
    ): RingsCalculator {
        val from = first.minusDays(RingsPolicy.BASELINE_DAYS + 1)
        return RingsCalculator(wellness.findBetween(from, today), rings.findBetween(from, today))
    }
}
