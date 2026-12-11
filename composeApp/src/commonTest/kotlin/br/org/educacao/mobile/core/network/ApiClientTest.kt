package br.org.educacao.mobile.core.network

import br.org.educacao.mobile.core.config.AppConfig
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApiClientTest {

    private val config = AppConfig.default()

    @Test
    fun clientUsesConfiguredBaseUrl() = runTest {
        val client = createHttpClient(
            config,
            MockEngine { request ->
                respond(
                    content = "{}",
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                ).also {
                    assertEquals("http://localhost:8080/ping", request.url.toString())
                }
            },
        )
        client.get("/ping").bodyAsText()
        client.close()
    }

    @Test
    fun clientReadsMockedJsonBody() = runTest {
        val client = createHttpClient(
            config,
            MockEngine {
                respond(
                    content = """{"ok":true}""",
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            },
        )
        assertEquals("""{"ok":true}""", client.get("/ping").bodyAsText())
        client.close()
    }

    @Test
    fun runApiReturnsSuccess() = runTest {
        val result = runApi { "ok" }
        assertTrue(result is ApiResult.Success && result.value == "ok")
    }

    @Test
    fun runApiMapsSerializationException() = runTest {
        val result = runApi<String> { throw SerializationException("bad json") }
        assertEquals(ApiResult.Failure(ApiError.Serialization), result)
    }

    @Test
    fun runApiMapsNetworkIOException() = runTest {
        val result = runApi<String> { throw kotlinx.io.IOException("offline") }
        assertEquals(ApiResult.Failure(ApiError.Network), result)
    }

    @Test
    fun runApiMapsUnknownException() = runTest {
        val result = runApi<String> { throw IllegalStateException("boom") }
        assertEquals(ApiResult.Failure(ApiError.Unknown), result)
    }

    @Test
    fun errorResponseStatusIsVisibleWithoutThrowing() = runTest {
        val client = createHttpClient(
            config,
            MockEngine { respondError(HttpStatusCode.NotFound) },
        )
        assertEquals(HttpStatusCode.NotFound, client.get("/missing").status)
        client.close()
    }
}
