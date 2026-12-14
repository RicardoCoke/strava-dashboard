package app.stravadashboard.domain.weight

import app.stravadashboard.domain.ports.WeightRepository
import app.stravadashboard.domain.ports.WithingsLinkRepository
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId

/**
 * The Weight page's data (feature 032, R6), from the local cache only. Without a Garmin key the cache is empty.
 * [links] is set only where Withings is offered (feature 033), and gives the page its Withings status.
 */
class WeightService(
    private val repo: WeightRepository,
    private val clock: Clock,
    private val zone: ZoneId,
    private val links: WithingsLinkRepository? = null,
) {
    suspend fun history(days: Int): WeightHistory {
        val today = LocalDate.now(clock.withZone(zone))
        val weighIns = repo.findBetween(WeightPolicy.pruneCutoff(today), today)
        val rangeStart = today.minusDays(days - 1L)
        return WeightHistory(
            WeightSeries.build(weighIns, rangeStart, today),
            WeeklyWeights.build(weighIns, rangeStart, today),
            links?.let { statusOf(it.get()) },
        )
    }

    private fun statusOf(link: WithingsLink?): WithingsStatus =
        when (link) {
            null -> WithingsStatus.NOT_CONNECTED
            is WithingsLink.Connected -> WithingsStatus.CONNECTED
            WithingsLink.Disconnected -> WithingsStatus.DISCONNECTED
        }
}
