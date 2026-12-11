package br.org.educacao.mobile.features.certificates.data

import br.org.educacao.mobile.core.config.AppConfig
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.createHttpClient
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CertificateRepositoryTest {

    private val noToken = AccessTokenProvider { null }
    private val withToken = AccessTokenProvider { "token-de-teste" }

    private fun MockRequestHandleScope.json(content: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(content, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun certificateJson(shared: Boolean = false) =
        """{"id":"cert1","userId":"u1","courseId":"c1","courseTitle":"Kotlin Básico","courseSlug":"kotlin-basico","code":"ABC123DEF456","status":"ACTIVE","shared":$shared,"issuedAt":"2026-12-11T12:00:00Z","revokedAt":null}"""

    @Test
    fun myCertificatesRequireAuthWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorCertificateRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            noToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.myCertificates())
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.certificate("cert1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.downloadPdf("cert1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.setShared("cert1", true))
        assertEquals(0, calls)
    }

    @Test
    fun myCertificatesParseRealBackendPayload() = runTest {
        val repo = KtorCertificateRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Get, request.method)
                    assertEquals("/api/v1/me/certificates", request.url.encodedPath)
                    json("[${certificateJson()}]")
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.myCertificates()
        assertTrue(result is ApiResult.Success)
        assertEquals("ABC123DEF456", result.value.first().code)
        assertEquals("ACTIVE", result.value.first().status)
    }

    @Test
    fun setSharedPostsSharedFlag() = runTest {
        val repo = KtorCertificateRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/api/v1/me/certificates/cert1/share", request.url.encodedPath)
                    json(certificateJson(shared = true))
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.setShared("cert1", true)
        assertTrue(result is ApiResult.Success)
        assertTrue(result.value.shared)
    }

    @Test
    fun downloadPdfReturnsBytesWithAuth() = runTest {
        val pdf = "%PDF-1.4 fake".encodeToByteArray()
        val repo = KtorCertificateRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Get, request.method)
                    assertEquals("/api/v1/me/certificates/cert1/download", request.url.encodedPath)
                    assertEquals("Bearer token-de-teste", request.headers[HttpHeaders.Authorization])
                    respond(pdf, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/pdf"))
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.downloadPdf("cert1")
        assertTrue(result is ApiResult.Success)
        assertEquals(pdf.size, result.value.size)
    }

    @Test
    fun verifyIsPublicAndDoesNotRequireToken() = runTest {
        var calls = 0
        val repo = KtorCertificateRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    calls++
                    assertEquals(HttpMethod.Get, request.method)
                    assertEquals("/api/v1/certificates/verify/ABC123DEF456", request.url.encodedPath)
                    assertEquals(null, request.headers[HttpHeaders.Authorization])
                    json(
                        """{"code":"ABC123DEF456","valid":true,"status":"ACTIVE","courseTitle":null,"issuedAt":"2026-12-11T12:00:00Z","shared":false}""",
                    )
                },
            ),
            noToken,
        )
        val result = repo.verify("ABC123DEF456")
        assertTrue(result is ApiResult.Success)
        assertTrue(result.value.valid)
        assertEquals("ACTIVE", result.value.status)
        assertEquals(null, result.value.courseTitle)
        assertEquals(1, calls)
    }

    @Test
    fun verifyRevokedReturnsStatusWithoutCourseTitle() = runTest {
        val repo = KtorCertificateRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine {
                    json(
                        """{"code":"XYZ","valid":false,"status":"REVOKED","courseTitle":null,"issuedAt":"2026-12-10T12:00:00Z","shared":false}""",
                    )
                },
            ),
            noToken,
        )
        val result = repo.verify("XYZ")
        assertTrue(result is ApiResult.Success)
        assertTrue(!result.value.valid)
        assertEquals("REVOKED", result.value.status)
    }

    @Test
    fun verifyBlankCodeIsRejectedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorCertificateRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            noToken,
        )
        val result = repo.verify("   ")
        assertTrue(result is ApiResult.Failure && result.error is ApiError.Validation)
        assertEquals(0, calls)
    }

    @Test
    fun certificateNotFoundMapsToHttp404() = runTest {
        val repo = KtorCertificateRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { respondError(HttpStatusCode.NotFound) },
                withToken,
            ),
            withToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Http(404)), repo.certificate("inexistente"))
    }

    @Test
    fun shareTextIncludesCourseTitleAndCode() {
        val certificate = Certificate(
            id = "cert1",
            userId = "u1",
            courseId = "c1",
            courseTitle = "Kotlin Básico",
            courseSlug = "kotlin-basico",
            code = "ABC123DEF456",
            status = "ACTIVE",
            shared = true,
            issuedAt = "2026-12-11T12:00:00Z",
        )
        val text = certificateShareText(certificate)
        assertTrue(text.contains("Kotlin Básico"))
        assertTrue(text.contains("ABC123DEF456"))
    }
}
