package app.stravadashboard.garmin

import app.stravadashboard.domain.weight.Kg
import app.stravadashboard.domain.weight.WeighIn
import app.stravadashboard.domain.weight.WeightFetchResult
import app.stravadashboard.domain.wellness.WellnessFetchResult
import app.stravadashboard.httpClient
import app.stravadashboard.testsupport.NOW
import app.stravadashboard.testsupport.fixedClock
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.core.read.ListAppender
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.slf4j.LoggerFactory
import java.io.IOException
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

// All keys, tokens and weights here are invented.
class GarminWeightSourceTest {
    private val key = "invented-garmin-key"
    private val oldest = LocalDate.of(2026, 11, 10)
    private val newest = LocalDate.of(2026, 12, 9)
    private val json = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<HttpRequestData>()
    private val tokenPath = "/personalapitoken-service/personal-api/personal-api-key/token"

    private fun resource(name: String): String = requireNotNull(javaClass.getResource("/garmin/$name")).readText()

    private fun MockRequestHandleScope.fixtures(request: HttpRequestData): HttpResponseData =
        if (request.url.encodedPath == tokenPath) {
            respond("invented-access-token", HttpStatusCode.OK)
        } else {
            respond(resource("weight-range.json"), HttpStatusCode.OK, json)
        }

    private fun fetch(
        from: LocalDate = oldest,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { fixtures(it) },
    ): WeightFetchResult {
        val engine =
            MockEngine { request ->
                requests += request
                if (request.url.encodedPath == tokenPath) fixtures(request) else handler(request)
            }
        return runBlocking {
            GarminWeightSource(GarminConnect(httpClient(engine), key, fixedClock())).fetch(from, newest)
        }
    }

    private fun status(
        code: HttpStatusCode,
        headers: Map<String, String> = emptyMap(),
    ): WeightFetchResult =
        fetch { respond("{}", code, headersOf(*headers.map { (name, value) -> name to listOf(value) }.toTypedArray())) }

    private fun failed(result: WellnessFetchResult) = WeightFetchResult.Failed(result)

    private val dataCalls get() = requests.filter { it.url.encodedPath != tokenPath }

    @Test
    fun `R1 - requests weight range with includeAll and bearer token`() {
        fetch()
        val call = dataCalls.single()
        assertEquals(
            "https://personal.connectapi.garmin.com/weight-service/weight/range/2026-11-10/2026-12-09?includeAll=true",
            call.url.toString(),
        )
        assertEquals("Bearer invented-access-token", call.headers[HttpHeaders.Authorization])
        assertEquals("application/json", call.headers[HttpHeaders.Accept])
    }

    @Test
    fun `R1 - 121 days go in two calls and stop at the first failure`() {
        val result = fetch(from = LocalDate.of(2026, 8, 11))
        assertEquals(
            listOf("2026-08-11/2026-11-09", "2026-11-10/2026-12-09"),
            dataCalls.map { it.url.encodedPath.substringAfter("range/") },
        )
        // Both chunks get the same December days: they are kept once, from the chunk they belong to.
        assertEquals(3, (result as WeightFetchResult.Ok).weighIns.size)

        requests.clear()
        val stopped = fetch(from = LocalDate.of(2026, 8, 11)) { respond("", HttpStatusCode.BadGateway) }
        assertEquals(failed(WellnessFetchResult.Unavailable), stopped)
        assertEquals(1, dataCalls.size)
    }

    @Test
    fun `R1 - first valid weigh-in per day in kg`() {
        val weighIns = (fetch() as WeightFetchResult.Ok).weighIns.associate { it.date.toString() to it.weight.value }
        // 8 Dec: the earlier of two weigh-ins; 7 Dec: latestWeight, as the list is empty; 6 Dec: first valid untimed.
        assertEquals(mapOf("2026-12-08" to 82.3, "2026-12-07" to 82.9, "2026-12-06" to 83.1), weighIns)
    }

    @Test
    fun `R1 - latestWeight fallback and bad dates skipped`() {
        val dto =
            GarminWeightRangeDto(
                listOf(
                    GarminDailyWeightSummaryDto("2026-12-01", GarminWeightMetricDto(81_000.0, 2L), null),
                    GarminDailyWeightSummaryDto("2026-12-02", GarminWeightMetricDto(0.0, 2L), emptyList()),
                    GarminDailyWeightSummaryDto("12/03/2026", GarminWeightMetricDto(81_000.0, 2L), null),
                    GarminDailyWeightSummaryDto(null, GarminWeightMetricDto(81_000.0, 2L), null),
                    GarminDailyWeightSummaryDto(
                        "2026-12-04",
                        null,
                        listOf(GarminWeightMetricDto(80_500.0, null), GarminWeightMetricDto(80_000.0, 5L)),
                    ),
                ),
            )
        assertEquals(
            listOf(WeighIn(LocalDate.of(2026, 12, 1), Kg(81.0)), WeighIn(LocalDate.of(2026, 12, 4), Kg(80.0))),
            GarminWeightSource.firstWeighIns(dto),
        )
    }

    @Test
    fun `R1 - 204 empty, 401 key rejected, 429 retry-after, 404 and bad JSON unavailable`() {
        assertEquals(WeightFetchResult.Ok(emptyList()), status(HttpStatusCode.NoContent))
        assertEquals(failed(WellnessFetchResult.KeyRejected), status(HttpStatusCode.Unauthorized))
        assertEquals(failed(WellnessFetchResult.KeyRejected), status(HttpStatusCode.Forbidden))
        assertEquals(
            failed(WellnessFetchResult.RateLimited(NOW.plusSeconds(120))),
            status(HttpStatusCode.TooManyRequests, mapOf(HttpHeaders.RetryAfter to "120")),
        )
        assertEquals(failed(WellnessFetchResult.Unavailable), status(HttpStatusCode.NotFound))
        assertEquals(failed(WellnessFetchResult.Unavailable), status(HttpStatusCode.InternalServerError))
        // A body without the summary list must not read as "no weigh-ins", which would wipe the cached range.
        assertEquals(
            failed(WellnessFetchResult.Unavailable),
            status(
                HttpStatusCode.OK,
                mapOf(
                    HttpHeaders.ContentType to "application/json",
                ),
            ),
        )
        assertEquals(failed(WellnessFetchResult.Unavailable), fetch { throw IOException("invented network failure") })
    }

    @Test
    fun `R1 - logs never contain weights, dates or urls`() {
        val appender = ListAppender<ILoggingEvent>().apply { start() }
        val root = LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME) as Logger
        root.addAppender(appender)
        try {
            fetch()
            status(HttpStatusCode.Unauthorized)
            status(HttpStatusCode.TooManyRequests)
            status(HttpStatusCode.BadGateway)
            fetch { throw IOException("weight-service 2026-12-08 $key") }
        } finally {
            root.detachAppender(appender)
        }
        val logged = appender.list.joinToString("\n") { it.formattedMessage + (it.throwableProxy?.message ?: "") }
        assertEquals(true, "Garmin Connect returned 5 weight days (3 with a weigh-in)" in logged, logged)
        listOf(
            key,
            "invented-access-token",
            "Bearer",
            "weight-service",
            "includeAll",
            "2026-",
            "82.3",
            "82300",
        ).forEach {
            assertFalse(it in logged, "log leaked '$it'")
        }
    }
}
