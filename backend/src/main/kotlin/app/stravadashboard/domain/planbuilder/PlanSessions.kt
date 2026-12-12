package app.stravadashboard.domain.planbuilder

import app.stravadashboard.domain.model.SECONDS_PER_MINUTE
import app.stravadashboard.domain.model.roundHalfUpToInt
import app.stravadashboard.domain.trainingplan.formatPlainNumber
import app.stravadashboard.domain.trainingplan.roundTwoDecimals

/**
 * One filled slot worked out. [km] is rounded to 2 decimals, and null with every minute 0 when the slot has an
 * [issue] or its pace is missing (027 AC8.4). [easyMinutes] go in the EASY row, cross-training included;
 * [runningEasyMinutes] leave cross-training out, for the split (AC8.3). A race's [text] is its type-row cell.
 */
internal data class SlotResult(
    val type: SessionType,
    val km: Double?,
    val easyMinutes: Int,
    val subtMinutes: Int,
    val runningEasyMinutes: Int,
    val text: String,
    val issue: String?,
)

/** Works out one session's km, minutes and text, or its issue (027 R7, AC7.3, AC10.4). */
internal object PlanSessions {
    /** [extraProblem] is a check that needs the rest of the day, used when the session itself is fine. */
    fun compute(
        session: DraftSession,
        paces: ResolvedPaces,
        extraProblem: String?,
    ): SlotResult {
        val issue = SessionChecks.problem(session) ?: extraProblem
        if (issue != null) return SlotResult(session.type, null, 0, 0, 0, "", issue)
        return when (session.type) {
            SessionType.EASY, SessionType.LONG -> run(session, paces.easy)
            SessionType.SUBT -> subt(session, paces)
            SessionType.RACE -> race(session)
            SessionType.BIKE, SessionType.SWIM, SessionType.GYM -> crossTraining(session)
        }
    }

    private fun run(
        s: DraftSession,
        easyPace: Double?,
    ): SlotResult {
        val entered = s.km?.let(::roundTwoDecimals)
        val text = if (entered != null) "${plain(entered)} km easy" else "${s.minutes?.toInt()}' easy"
        if (easyPace == null) return missingPace(s.type, text)
        // km given: its minutes at the Easy pace; minutes given: its km at the Easy pace.
        val minutes = s.minutes?.toInt() ?: roundHalfUpToInt((entered ?: 0.0) * easyPace / SECONDS_PER_MINUTE)
        val km = entered ?: roundTwoDecimals(minutes * SECONDS_PER_MINUTE / easyPace)
        return SlotResult(s.type, km, minutes, 0, minutes, text, null)
    }

    private fun subt(
        s: DraftSession,
        paces: ResolvedPaces,
    ): SlotResult {
        val wuCd = s.wuCdMinutes?.toInt() ?: 0
        val reps = s.reps?.toInt() ?: 0
        val repMinutes = s.repMinutes?.toInt() ?: 0
        val repsText = "${reps}x$repMinutes' subT"
        val text = if (wuCd > 0) "$wuCd' WU/CD + $repsText" else repsText
        val easyPart = if (wuCd > 0) paces.easy?.let { wuCd * SECONDS_PER_MINUTE / it } else 0.0
        val repsPart = paces.hm?.let { reps * repMinutes * SECONDS_PER_MINUTE / it }
        return if (easyPart == null || repsPart == null) {
            missingPace(s.type, text)
        } else {
            SlotResult(s.type, roundTwoDecimals(easyPart + repsPart), wuCd, reps * repMinutes, wuCd, text, null)
        }
    }

    private fun race(s: DraftSession): SlotResult {
        val km = roundTwoDecimals(s.km ?: 0.0)
        return SlotResult(s.type, km, 0, 0, 0, "RACE ${plain(km)}K", null)
    }

    private fun crossTraining(s: DraftSession): SlotResult {
        val minutes = s.minutes?.toInt() ?: 0
        val name =
            s.type.name
                .lowercase()
                .replaceFirstChar { it.uppercase() }
        return SlotResult(s.type, 0.0, minutes, 0, 0, "$name $minutes'", null)
    }

    private fun missingPace(
        type: SessionType,
        text: String,
    ): SlotResult = SlotResult(type, null, 0, 0, 0, text, null)

    /** "42,2", "10", "8,56": the decimal comma of the plan CSV. */
    private fun plain(value: Double): String = formatPlainNumber(value).replace('.', ',')
}
