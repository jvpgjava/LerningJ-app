package br.org.educacao.mobile.features.creator.data

import br.org.educacao.mobile.core.config.AppConfig
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.createHttpClient
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CreatorRepositoryTest {

    private val noToken = AccessTokenProvider { null }
    private val withToken = AccessTokenProvider { "token-de-teste" }

    private fun MockRequestHandleScope.json(content: String) =
        respond(content, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    @Test
    fun withoutTokenDashboardReturnsUnauthorizedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorCreatorRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            noToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.dashboard())
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.myCourses())
        assertEquals(0, calls)
    }

    @Test
    fun dashboardParsesCountsAndRecentCourses() = runTest {
        val repo = KtorCreatorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals("/api/v1/creator/dashboard", request.url.encodedPath)
                    assertEquals("Bearer token-de-teste", request.headers[HttpHeaders.Authorization])
                    json(
                        """{"draft":2,"inReview":1,"approved":0,"published":3,"archived":0,"pendingReviews":1,"totalEnrollments":42,"totalCompletions":7,"recentCourses":[{"id":"c1","slug":"kotlin-basico","title":"Kotlin Básico","status":"PUBLISHED"}]}""",
                    )
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.dashboard()
        assertTrue(result is ApiResult.Success)
        assertEquals(2L, result.value.draft)
        assertEquals(42L, result.value.totalEnrollments)
        assertEquals("Kotlin Básico", result.value.recentCourses.first().title)
    }

    @Test
    fun metricsAndMaterialsParse() = runTest {
        val repo = KtorCreatorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/api/v1/creator/courses/c1/metrics" -> json(
                            """{"courseId":"c1","enrollments":10,"activeEnrollments":8,"completions":3,"averageProgressPercent":55.5,"lessons":12,"materialsValidated":4,"materialsQuarantined":1}""",
                        )
                        "/api/v1/creator/courses/c1/materials" -> json(
                            """[{"id":"m1","courseId":"c1","fileName":"aula1.pdf","sizeBytes":1048576,"mimeType":"application/pdf","license":null,"indexEligible":true,"status":"VALIDATED","createdAt":"2026-12-11T09:00:00Z"},{"id":"m2","courseId":"c1","fileName":"suspeito.exe","sizeBytes":512,"mimeType":"application/octet-stream","license":null,"indexEligible":false,"status":"QUARANTINED","createdAt":"2026-12-11T09:05:00Z"}]""",
                        )
                        "/api/v1/creator/courses/c1/index-status" -> json(
                            """[{"materialId":"m1","fileName":"aula1.pdf","status":"VALIDATED","indexEligible":true,"indexStatus":"PENDING_INDEX"}]""",
                        )
                        else -> json("{}")
                    }
                },
                withToken,
            ),
            withToken,
        )
        val metrics = repo.metrics("c1")
        assertTrue(metrics is ApiResult.Success)
        assertEquals(55.5, metrics.value.averageProgressPercent)
        assertEquals(1L, metrics.value.materialsQuarantined)
        val materials = repo.materials("c1")
        assertTrue(materials is ApiResult.Success)
        assertEquals("QUARANTINED", materials.value.last().status)
        val index = repo.indexStatus("c1")
        assertTrue(index is ApiResult.Success)
        assertEquals("PENDING_INDEX", index.value.first().indexStatus)
    }

    @Test
    fun downloadReturnsSignedUrl() = runTest {
        val repo = KtorCreatorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals("/api/v1/materials/m1/download", request.url.encodedPath)
                    json(
                        """{"downloadUrl":"https://storage.exemplo/materials/m1/file?token=abc","expiresAt":"2026-12-11T10:15:00Z"}""",
                    )
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.downloadUrl("m1")
        assertTrue(result is ApiResult.Success)
        assertTrue(result.value.downloadUrl.contains("token=abc"))
    }

    @Test
    fun formatSizeFormatsBytes() {
        assertEquals("512 B", formatSize(512))
        assertEquals("2 KB", formatSize(2048))
        assertEquals("1.0 MB", formatSize(1048576))
    }
}
