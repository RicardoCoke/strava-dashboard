package app.stravadashboard.api

import app.stravadashboard.module
import app.stravadashboard.testsupport.testConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

class HealthRoutesTest {
    @Test
    fun `health endpoint returns ok`() =
        testApplication {
            application { module(testConfig(), garminEngine = MockEngine { respondError(HttpStatusCode.NotFound) }) }

            val response = client.get("/api/health")

            assertEquals(HttpStatusCode.OK, response.status)
            assertEquals("""{"status":"ok"}""", response.bodyAsText())
        }

    @Test
    fun `a website that points its own domain at this server is refused`() =
        testApplication {
            application { module(testConfig(), garminEngine = MockEngine { respondError(HttpStatusCode.NotFound) }) }

            suspend fun status(host: String) = client.get("/api/health") { header(HttpHeaders.Host, host) }.status

            for (host in listOf("localhost", "pi", "pi.local:8080", "192.0.2.10:8080", "[2001:db8::a]:8080")) {
                assertEquals(HttpStatusCode.OK, status(host), host)
            }
            for (host in listOf("attacker.example", "attacker.example:8080", "pi.local.attacker.example")) {
                assertEquals(HttpStatusCode.Forbidden, status(host), host)
            }
        }
}
