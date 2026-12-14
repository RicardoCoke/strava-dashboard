package app.stravadashboard.withings

import app.stravadashboard.domain.ports.WeightSource
import app.stravadashboard.domain.ports.WithingsLinkRepository
import app.stravadashboard.domain.weight.Kg
import app.stravadashboard.domain.weight.WeighIn
import app.stravadashboard.domain.weight.WeightFetchResult
import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.weight.WithingsTokens
import app.stravadashboard.domain.wellness.WellnessFetchResult
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import org.slf4j.LoggerFactory
import java.math.BigDecimal
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Weigh-ins (feature 033) from Withings once a link exists, before that from [untilLinked] (Garmin, 032): the first
 * valid one of each local day, in kg. The access token is renewed before it expires and the rotated tokens are saved
 * first; tokens Withings rejects are deleted, and the link stays as "disconnected" with no fallback to Garmin.
 * Weights, dates and tokens are never logged.
 */
class WithingsWeightSource(
    private val client: WithingsClient,
    private val links: WithingsLinkRepository,
    private val untilLinked: WeightSource,
    private val clock: Clock,
    private val zone: ZoneId,
) : WeightSource {
    override suspend fun fetch(
        oldest: LocalDate,
        newest: LocalDate,
    ): WeightFetchResult =
        when (val link = links.get()) {
            null -> untilLinked.fetch(oldest, newest)
            WithingsLink.Disconnected -> WeightFetchResult.Failed(WellnessFetchResult.KeyRejected)
            is WithingsLink.Connected -> fetchLinked(Session(link.tokens), oldest, newest)
        }

    private suspend fun fetchLinked(
        session: Session,
        oldest: LocalDate,
        newest: LocalDate,
    ): WeightFetchResult {
        val start = oldest.atStartOfDay(zone).toEpochSecond()
        val end = newest.plusDays(1).atStartOfDay(zone).toEpochSecond() - 1
        val renewal = if (session.expiresSoon()) session.renew() else null
        // Any rejection that is left, of the refresh token or of a renewed access token, ends the link.
        return when (val outcome = renewal ?: pages(session, start, end, offset = null, page = 1, emptyList())) {
            is WithingsCall.Ok -> {
                val weighIns = firstWeighIns(outcome.value, oldest..newest, zone)
                log.info(
                    "Withings returned {} measure groups ({} days with a weigh-in)",
                    outcome.value.size,
                    weighIns.size,
                )
                WeightFetchResult.Ok(weighIns)
            }
            WithingsCall.Rejected -> {
                links.disconnect()
                log.info("Withings tokens rejected; disconnected")
                WeightFetchResult.Failed(WellnessFetchResult.KeyRejected)
            }
            is WithingsCall.RateLimited -> WeightFetchResult.Failed(WellnessFetchResult.RateLimited(outcome.until))
            WithingsCall.Unavailable -> WeightFetchResult.Failed(WellnessFetchResult.Unavailable)
        }
    }

    /** Every measure group, page by page; a failed page, or paging that doesn't move on, fails them all (AC4.5). */
    @Suppress("LongParameterList")
    private suspend fun pages(
        session: Session,
        start: Long,
        end: Long,
        offset: Int?,
        page: Int,
        groups: List<WithingsMeasureGroup>,
    ): WithingsCall<List<WithingsMeasureGroup>> =
        when (val call = session.authorized { client.measures(it, start, end, offset) }) {
            is WithingsCall.Ok -> {
                val all = groups + call.value.measuregrps.orEmpty()
                val next = call.value.offset?.takeIf { it > (offset ?: 0) }
                when {
                    !call.value.hasMore() -> WithingsCall.Ok(all)
                    next == null || page == MAX_PAGES -> WithingsCall.Unavailable
                    else -> pages(session, start, end, next, page + 1, all)
                }
            }
            WithingsCall.Rejected -> WithingsCall.Rejected
            is WithingsCall.RateLimited -> call
            WithingsCall.Unavailable -> WithingsCall.Unavailable
        }

    /** One fetch's tokens: renewed at most once, and saved before the new access token is used (AC5.1, AC5.3). */
    private inner class Session(
        private var tokens: WithingsTokens,
    ) {
        private var renewed = false

        fun expiresSoon(): Boolean = tokens.accessExpiresAt < clock.instant().plus(TOKEN_MARGIN)

        /** A rejected access token gets one renewal and one retry, unless it was already renewed in this fetch. */
        suspend fun <T> authorized(send: suspend (String) -> WithingsCall<T>): WithingsCall<T> {
            val first = send(tokens.accessToken)
            return if (first == WithingsCall.Rejected && !renewed) renew() ?: send(tokens.accessToken) else first
        }

        /** Null once renewed and saved; otherwise why not. */
        suspend fun renew(): WithingsCall<Nothing>? {
            renewed = true
            return when (val call = client.refresh(tokens.refreshToken)) {
                is WithingsCall.Ok -> {
                    links.save(call.value)
                    tokens = call.value
                    null
                }
                WithingsCall.Rejected -> WithingsCall.Rejected
                is WithingsCall.RateLimited -> call
                WithingsCall.Unavailable -> WithingsCall.Unavailable
            }
        }
    }

    internal companion object {
        private val TOKEN_MARGIN: Duration = Duration.ofMinutes(5)
        private const val MAX_PAGES = 10
        private const val REAL_MEASURE = 1
        private const val WEIGHT = 1

        /** 1: the scale couldn't tell whose weight it was; 4: estimated at sign-up. */
        private val SKIPPED_ATTRIBS = setOf(1, 4)
        private val log = LoggerFactory.getLogger(WithingsWeightSource::class.java)

        private fun WithingsMeasureBody.hasMore(): Boolean =
            more?.booleanOrNull ?: (more?.intOrNull ?: 0).let { it != 0 }

        /**
         * Per local day in [days], the weight of the earliest valid group (ties in list order). A group counts when it
         * is a real measure, not ambiguous or a sign-up estimate, dated, and has a type-1 measure above 0 kg.
         */
        fun firstWeighIns(
            groups: List<WithingsMeasureGroup>,
            days: ClosedRange<LocalDate>,
            zone: ZoneId,
        ): List<WeighIn> =
            groups
                .filter { it.category == REAL_MEASURE && it.attrib !in SKIPPED_ATTRIBS }
                .mapNotNull { group ->
                    val date = group.date
                    val kg = group.measures.orEmpty().firstNotNullOfOrNull(::kg)
                    if (date == null || kg == null) null else Timed(Instant.ofEpochSecond(date), kg)
                }.filter { it.at.atZone(zone).toLocalDate() in days }
                .groupBy { it.at.atZone(zone).toLocalDate() }
                .map { (day, weighIns) -> WeighIn(day, Kg(weighIns.minBy { it.at }.kg)) }
                .sortedBy { it.date }

        private fun kg(measure: WithingsMeasure): Double? {
            val value = measure.value
            val unit = measure.unit
            if (measure.type != WEIGHT || value == null || unit == null) return null
            return BigDecimal
                .valueOf(value)
                .scaleByPowerOfTen(unit)
                .toDouble()
                .takeIf { it > 0 }
        }

        private class Timed(
            val at: Instant,
            val kg: Double,
        )
    }
}
