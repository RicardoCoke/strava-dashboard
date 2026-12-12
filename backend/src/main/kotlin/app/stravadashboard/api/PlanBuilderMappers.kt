package app.stravadashboard.api

import app.stravadashboard.domain.planbuilder.DraftDay
import app.stravadashboard.domain.planbuilder.DraftPace
import app.stravadashboard.domain.planbuilder.DraftSession
import app.stravadashboard.domain.planbuilder.DraftWeek
import app.stravadashboard.domain.planbuilder.PlanDraft
import app.stravadashboard.domain.planbuilder.PlanPreview
import app.stravadashboard.domain.planbuilder.SessionType
import java.time.LocalDate

private const val MAX_WEEKS = 30
private const val DAYS_PER_WEEK = 7
private const val MAX_PACE_ROWS = 10
private const val MAX_LABEL_CHARS = 20
private const val MAX_NOTE_CHARS = 60
private val SESSION_TYPES = SessionType.entries.associateBy { it.name.lowercase() }
private val ISO_DATE = Regex("""^\d{4}-\d{2}-\d{2}$""")

/**
 * The draft, or an [IllegalArgumentException] when the request breaks the contract (027 AC12.3). Values a
 * person can get wrong on the page (paces, minutes, km) are checked later and come back as issues instead.
 */
fun PlanPreviewRequest.toDomain(): PlanDraft {
    require(weeks.size in 1..MAX_WEEKS && weeks.all { it.days.size == DAYS_PER_WEEK })
    require(paces.size <= MAX_PACE_ROWS && paces.distinctBy { it.label.lowercase() }.size == paces.size)
    require(paces.all { it.label.isNotBlank() && isOneLine(it.label, MAX_LABEL_CHARS) })
    require(raceDate.isEmpty() || ISO_DATE.matches(raceDate))
    return PlanDraft(
        raceDate = raceDate.takeIf { it.isNotEmpty() }?.let(LocalDate::parse),
        paces = paces.map { DraftPace(it.label, it.isRange, it.target, it.min, it.max) },
        weeks = weeks.map { week -> DraftWeek(week.days.map { it.toDomain() }) },
    )
}

private fun DraftDayDto.toDomain(): DraftDay {
    require(isOneLine(note, MAX_NOTE_CHARS))
    return DraftDay(note, am?.toDomain(), pm?.toDomain())
}

private fun DraftSessionDto.toDomain(): DraftSession =
    DraftSession(requireNotNull(SESSION_TYPES[type]), km, minutes, wuCdMinutes, reps, repMinutes)

private fun isOneLine(
    text: String,
    maxChars: Int,
): Boolean = text.length <= maxChars && '\n' !in text && '\r' !in text

fun PlanPreview.toDto(): PlanPreviewResponse =
    PlanPreviewResponse(
        startDate = startDate?.toString(),
        weeks =
            weeks.map { week ->
                WeekPreviewDto(
                    distanceKm = week.distance.value,
                    easyPercent = week.easyPercent,
                    subtPercent = week.subtPercent,
                    days = week.days.map { DayPreviewDto(it.distance.value, it.amKm?.value, it.pmKm?.value) },
                )
            },
        issues = issues.map { PlanIssueDto(it.week, it.day?.name, it.slot?.name?.lowercase(), it.pace, it.message) },
        csv = csv,
        fileName = fileName,
    )
