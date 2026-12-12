package app.stravadashboard.domain.planbuilder

import java.time.DayOfWeek
import java.time.LocalDate

// Invented paces and sessions: the example draft E1 of docs/features/027-plan-builder/specs.md.

internal fun easy(
    minutes: Double? = null,
    km: Double? = null,
) = DraftSession(SessionType.EASY, km, minutes, null, null, null)

internal fun long(minutes: Double) = DraftSession(SessionType.LONG, null, minutes, null, null, null)

internal fun subt(
    wuCd: Double?,
    reps: Double?,
    repMinutes: Double?,
) = DraftSession(SessionType.SUBT, null, null, wuCd, reps, repMinutes)

internal fun race(km: Double?) = DraftSession(SessionType.RACE, km, null, null, null, null)

internal fun cross(
    type: SessionType,
    minutes: Double?,
) = DraftSession(type, null, minutes, null, null, null)

internal fun day(
    am: DraftSession? = null,
    pm: DraftSession? = null,
    note: String? = null,
) = DraftDay(note, am, pm)

/** A Monday-to-Sunday week; days not given are empty. */
internal fun week(vararg days: Pair<DayOfWeek, DraftDay>): DraftWeek {
    val byDay = days.toMap()
    return DraftWeek(DayOfWeek.entries.map { byDay[it] ?: day() })
}

internal val E1_PACES =
    listOf(
        DraftPace("Easy", isRange = false, target = "6:00", min = "", max = ""),
        DraftPace("HM", isRange = true, target = "4:15", min = "4:10", max = "4:20"),
    )

internal val E1_WEEK_1 =
    week(
        DayOfWeek.TUESDAY to day(am = subt(25.0, 3.0, 10.0), note = "hilly route"),
        DayOfWeek.WEDNESDAY to day(am = easy(minutes = 50.0)),
        DayOfWeek.THURSDAY to day(am = easy(km = 10.0)),
        DayOfWeek.FRIDAY to day(am = easy(minutes = 50.0), pm = cross(SessionType.GYM, 40.0)),
        DayOfWeek.SATURDAY to day(pm = cross(SessionType.BIKE, 60.0)),
        DayOfWeek.SUNDAY to day(am = long(100.0), note = "long run"),
    )

internal val E1_RACE_WEEK =
    week(
        DayOfWeek.WEDNESDAY to day(am = easy(minutes = 30.0)),
        DayOfWeek.SUNDAY to day(am = race(42.2)),
    )

internal val E1 = PlanDraft(LocalDate.of(2027, 4, 25), E1_PACES, listOf(E1_WEEK_1, E1_RACE_WEEK))
