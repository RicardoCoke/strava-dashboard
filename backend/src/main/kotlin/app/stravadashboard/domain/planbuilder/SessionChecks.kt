package app.stravadashboard.domain.planbuilder

import app.stravadashboard.domain.trainingplan.roundTwoDecimals

/** The slot issues a session can have on its own (027 AC6.1, AC6.2); fields its type doesn't use are ignored. */
internal object SessionChecks {
    const val MAX_SESSION_KM = 300.0
    const val MAX_SESSION_MINUTES = 720
    const val MAX_WU_CD_MINUTES = 180
    const val MAX_REPS = 50
    const val MAX_REP_MINUTES = 60
    private const val MIN_SESSION_KM = 0.01
    private const val KM_RANGE = "Enter km from 0.01 to 300."
    private const val WHOLE_MINUTES = "Enter whole minutes from 1 to 720."

    fun problem(s: DraftSession): String? =
        when (s.type) {
            SessionType.EASY, SessionType.LONG -> runProblem(s)
            SessionType.SUBT -> subtProblem(s)
            SessionType.RACE -> if (s.km == null) "Enter the race distance in km." else kmProblem(s.km)
            SessionType.BIKE, SessionType.SWIM, SessionType.GYM ->
                if (s.minutes == null) "Enter the minutes." else minutesProblem(s.minutes)
        }

    private fun runProblem(s: DraftSession): String? =
        when {
            s.km == null && s.minutes == null -> "Enter km or minutes."
            s.km != null && s.minutes != null -> "Enter km or minutes, not both."
            s.km != null -> kmProblem(s.km)
            else -> s.minutes?.let(::minutesProblem)
        }

    private fun subtProblem(s: DraftSession): String? =
        when {
            s.reps == null || s.repMinutes == null -> "Enter the reps, like 3 × 10 min."
            !isWhole(s.reps, 1, MAX_REPS) || !isWhole(s.repMinutes, 1, MAX_REP_MINUTES) ->
                "Enter 1 to 50 reps of 1 to 60 whole minutes."
            s.wuCdMinutes != null && !isWhole(s.wuCdMinutes, 0, MAX_WU_CD_MINUTES) ->
                "Enter whole WU/CD minutes from 0 to 180."
            else -> null
        }

    private fun kmProblem(km: Double): String? =
        if (roundTwoDecimals(km) in MIN_SESSION_KM..MAX_SESSION_KM) null else KM_RANGE

    private fun minutesProblem(minutes: Double): String? =
        if (isWhole(minutes, 1, MAX_SESSION_MINUTES)) null else WHOLE_MINUTES

    private fun isWhole(
        value: Double,
        min: Int,
        max: Int,
    ): Boolean = value % 1.0 == 0.0 && value >= min && value <= max
}
