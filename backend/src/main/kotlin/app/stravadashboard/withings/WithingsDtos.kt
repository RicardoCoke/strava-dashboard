package app.stravadashboard.withings

import app.stravadashboard.domain.weight.WithingsTokens
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

// Only the Withings fields feature 033 uses; everything else (userid, scope, deviceid, time zones, other measure
// types) is never decoded. Every field is optional, so a missing one is a skipped value, not a failed call.

/** Every Withings answer: a `status` (0 is OK) and a `body`, decoded only when the status is 0. */
@Serializable
internal data class WithingsResponse(
    val status: Int? = null,
    val body: JsonElement? = null,
)

@Serializable
internal data class WithingsTokenBody(
    @SerialName("access_token") val accessToken: String? = null,
    @SerialName("refresh_token") val refreshToken: String? = null,
    @SerialName("expires_in") val expiresIn: Long? = null,
)

/** Null, so the call is Unavailable, unless both tokens and a positive lifetime are there. */
internal fun WithingsTokenBody.toTokens(now: Instant): WithingsTokens? {
    val access = accessToken?.takeIf { it.isNotEmpty() }
    val refresh = refreshToken?.takeIf { it.isNotEmpty() }
    val lifetime = expiresIn?.takeIf { it > 0 }
    return if (access == null || refresh == null || lifetime == null) {
        null
    } else {
        WithingsTokens(access, refresh, now.plusSeconds(lifetime))
    }
}

/** `more` is 0/1 or a boolean. */
@Serializable
internal data class WithingsMeasureBody(
    val measuregrps: List<WithingsMeasureGroup>? = null,
    val more: JsonPrimitive? = null,
    val offset: Int? = null,
)

@Serializable
internal data class WithingsMeasureGroup(
    val date: Long? = null,
    val attrib: Int? = null,
    val category: Int? = null,
    val measures: List<WithingsMeasure>? = null,
)

/** A value of [value] × 10^[unit]; type 1 is weight in kg. */
@Serializable
internal data class WithingsMeasure(
    val value: Long? = null,
    val type: Int? = null,
    val unit: Int? = null,
)
