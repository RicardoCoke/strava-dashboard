package app.stravadashboard.domain.calendar

import app.stravadashboard.config.LthrSetting
import app.stravadashboard.domain.ports.RunRepository
import app.stravadashboard.domain.trainingload.HrZones
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/** The calendar from the local store only. Without a valid LTHR it still answers, with load-based values null. */
class CalendarService(
    private val lthr: LthrSetting,
    private val runs: RunRepository,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    suspend fun get(weeks: Int): TrainingCalendar =
        CalendarBuilder.build(
            runs = runs.findAll(),
            zones = (lthr as? LthrSetting.Valid)?.let { HrZones.of(it.lthr) },
            today = LocalDate.now(clock.withZone(zone)),
            weekCount = weeks,
        )
}
