package app.stravadashboard.domain.rings

import java.time.LocalDate

enum class SickAnswer { YES, NO, DISMISSED }

/** A band on the Recovery graphs: "Sick?" until answered, "Sick" after a Yes (feature 026). */
enum class SickMark { POSSIBLE, CONFIRMED }

/** The sick-day rule and which days it asks about (feature 026). Pure. */
object SickDays {
    /** Thresholds are inclusive, in the same form as 015's resting HR and HRV flags. */
    fun matches(
        recoveryPercent: Int,
        restingHr: Double,
        restingHrBaseline: Double,
        hrv: Double,
        hrvBaseline: Double,
    ): Boolean =
        recoveryPercent < RingsPolicy.SICK_RECOVERY_BELOW &&
            restingHr - restingHrBaseline >= RingsPolicy.SICK_RHR_RISE_BPM &&
            (hrv - hrvBaseline) / hrvBaseline <= -RingsPolicy.SICK_HRV_DROP_FRACTION

    /** A stored answer wins over the data: Yes keeps the band, No removes it. */
    fun mark(
        looksSick: Boolean,
        answer: SickAnswer?,
    ): SickMark? =
        when {
            answer == SickAnswer.YES -> SickMark.CONFIRMED
            answer == SickAnswer.NO || !looksSick -> null
            else -> SickMark.POSSIBLE
        }

    /** The most recent flagged day of the last 3, if it has no answer yet. */
    fun promptDate(
        today: LocalDate,
        looksSick: (LocalDate) -> Boolean,
        answers: Map<LocalDate, SickAnswer>,
    ): LocalDate? =
        (0L until RingsPolicy.SICK_ASK_DAYS)
            .map(today::minusDays)
            .firstOrNull(looksSick)
            ?.takeIf { it !in answers }

    /** The flagged, unanswered days just before [date], newest first, back to [earliest]: what one Yes covers. */
    fun runBefore(
        date: LocalDate,
        earliest: LocalDate,
        looksSick: (LocalDate) -> Boolean,
        answers: Map<LocalDate, SickAnswer>,
    ): List<LocalDate> =
        generateSequence(date.minusDays(1)) { it.minusDays(1) }
            .takeWhile { it >= earliest && it !in answers && looksSick(it) }
            .toList()
}
