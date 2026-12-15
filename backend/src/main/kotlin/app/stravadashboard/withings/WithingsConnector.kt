package app.stravadashboard.withings

import app.stravadashboard.domain.ports.WithingsLinkRepository
import app.stravadashboard.domain.weight.WeightFetchResult
import app.stravadashboard.domain.weight.WeightSync
import app.stravadashboard.domain.weight.WithingsLink
import app.stravadashboard.domain.wellness.WellnessFetchResult
import org.slf4j.LoggerFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import java.util.concurrent.atomic.AtomicReference

/**
 * The one-time Withings consent (feature 033, R2 and R3) and the re-sync button (034). The pending OAuth `state` lives
 * in memory only: one at a time, single-use and valid for 10 minutes. Each callback logs one result line, never the
 * code, state or tokens.
 */
class WithingsConnector(
    private val client: WithingsClient,
    private val links: WithingsLinkRepository,
    private val weight: WeightSync,
    private val clock: Clock,
    private val zone: ZoneId,
) {
    private class Pending(
        val state: String,
        val createdAt: Instant,
    )

    private enum class Result { CONNECTED, STATE_INVALID, DENIED, TOKEN_REJECTED, RATE_LIMITED, UNAVAILABLE }

    private val pending = AtomicReference<Pending?>(null)

    /** A fresh state, replacing any earlier one; returns the Withings consent URL. */
    fun start(): String {
        val bytes = ByteArray(STATE_BYTES).also(random::nextBytes)
        val state = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        pending.set(Pending(state, clock.instant()))
        return client.authorizeUrl(state)
    }

    /** Withings' redirect back. Any outcome uses up the pending state; only a success changes anything. */
    suspend fun finish(
        code: String?,
        state: String?,
        error: String?,
    ) {
        log.info("Withings connect finished: result={}", connect(code, state, error))
    }

    /** Fetches weigh-ins now. Only with a link: without one, the weight source would fall back to Garmin. */
    suspend fun resync(): WeightFetchResult =
        if (links.get() is WithingsLink.Connected) {
            weight.resync(today())
        } else {
            WeightFetchResult.Failed(WellnessFetchResult.KeyRejected)
        }

    private suspend fun connect(
        code: String?,
        state: String?,
        error: String?,
    ): Result {
        val expected = pending.getAndSet(null)
        return when {
            expected == null || !expected.accepts(state) -> Result.STATE_INVALID
            error != null || code.isNullOrEmpty() -> Result.DENIED
            else -> exchange(code)
        }
    }

    private fun Pending.accepts(state: String?): Boolean =
        state != null &&
            clock.instant() < createdAt.plus(STATE_LIFETIME) &&
            MessageDigest.isEqual(this.state.toByteArray(), state.toByteArray())

    private suspend fun exchange(code: String): Result =
        when (val call = client.exchange(code)) {
            is WithingsCall.Ok -> {
                weight.switchSource(today()) { links.save(call.value) }
                Result.CONNECTED
            }
            WithingsCall.Rejected -> Result.TOKEN_REJECTED
            is WithingsCall.RateLimited -> Result.RATE_LIMITED
            WithingsCall.Unavailable -> Result.UNAVAILABLE
        }

    private fun today(): LocalDate = LocalDate.now(clock.withZone(zone))

    private companion object {
        const val STATE_BYTES = 32
        val STATE_LIFETIME: Duration = Duration.ofMinutes(10)
        val random = SecureRandom()
        val log = LoggerFactory.getLogger(WithingsConnector::class.java)
    }
}
