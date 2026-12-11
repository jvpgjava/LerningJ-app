package br.org.educacao.mobile.features.paths.data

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

class PathRepositoryTest {

    private val noToken = AccessTokenProvider { null }
    private val withToken = AccessTokenProvider { "token-de-teste" }

    private fun MockRequestHandleScope.json(content: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(content, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun pathJson() =
        """{"id":"p1","title":"Trilha Kotlin","description":"Do zero ao avançado","ownerId":"o1","status":"PUBLISHED","createdAt":"2026-12-11T09:00:00Z"}"""

    @Test
    fun listPathsIsPublicAndParsesRealBackendPayload() = runTest {
        var calls = 0
        val repo = KtorPathRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    calls++
                    assertEquals(HttpMethod.Get, request.method)
                    assertEquals("/api/v1/paths", request.url.encodedPath)
                    json("[${pathJson()}]")
                },
            ),
            noToken,
        )
        val result = repo.paths()
        assertTrue(result is ApiResult.Success)
        assertEquals(1, result.value.size)
        assertEquals("Trilha Kotlin", result.value.first().title)
        assertEquals(1, calls)
    }

    @Test
    fun detailAndProgressRequireAuthWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorPathRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            noToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.path("p1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.pathCourses("p1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.pathProgress("p1"))
        assertEquals(
            ApiResult.Failure(ApiError.Unauthorized),
            repo.submitProject("p1", SubmitProjectRequest("Projeto", null, "https://exemplo.org/p")),
        )
        assertEquals(0, calls)
    }

    @Test
    fun progressParsesCoursesWithEnrollmentState() = runTest {
        val repo = KtorPathRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals("/api/v1/paths/p1/progress", request.url.encodedPath)
                    json(
                        """{"pathId":"p1","title":"Trilha Kotlin","overallPercent":50.0,"courses":[{"courseId":"c1","courseTitle":"Kotlin Básico","enrolled":true,"completed":true,"progressPercent":100.0},{"courseId":"c2","courseTitle":"Kotlin Avançado","enrolled":false,"completed":false,"progressPercent":0.0}]}""",
                    )
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.pathProgress("p1")
        assertTrue(result is ApiResult.Success)
        assertEquals(50.0, result.value.overallPercent)
        assertEquals(2, result.value.courses.size)
        assertTrue(result.value.courses.first().completed)
        assertTrue(!result.value.courses.last().enrolled)
    }

    @Test
    fun pathCoursesParsePrerequisites() = runTest {
        val repo = KtorPathRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine {
                    json(
                        """[{"courseId":"c1","position":0,"prerequisiteCourseId":null},{"courseId":"c2","position":1,"prerequisiteCourseId":"c1"}]""",
                    )
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.pathCourses("p1")
        assertTrue(result is ApiResult.Success)
        assertEquals("c1", result.value.last().prerequisiteCourseId)
    }

    @Test
    fun submitProjectPostsAndParsesSubmission() = runTest {
        val repo = KtorPathRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/api/v1/paths/p1/projects", request.url.encodedPath)
                    json(
                        """{"id":"s1","pathId":"p1","userId":"u1","title":"Meu projeto","description":"Descrição","portfolioUrl":"https://exemplo.org/p","status":"SUBMITTED","feedback":null,"submittedAt":"2026-12-11T11:00:00Z","reviewedAt":null}""",
                        HttpStatusCode.Created,
                    )
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.submitProject(
            "p1",
            SubmitProjectRequest("Meu projeto", "Descrição", "https://exemplo.org/p"),
        )
        assertTrue(result is ApiResult.Success)
        assertEquals("SUBMITTED", result.value.status)
    }

    @Test
    fun submitProjectWithoutCompletedCourseMapsToHttp409() = runTest {
        val repo = KtorPathRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { respondError(HttpStatusCode.Conflict) },
                withToken,
            ),
            withToken,
        )
        val result = repo.submitProject(
            "p1",
            SubmitProjectRequest("Projeto", null, "https://exemplo.org/p"),
        )
        assertEquals(ApiResult.Failure(ApiError.Http(409)), result)
    }

    @Test
    fun invalidProjectIsRejectedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorPathRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            withToken,
        )
        val httpUrl = repo.submitProject(
            "p1",
            SubmitProjectRequest("Projeto", null, "http://exemplo.org/p"),
        )
        assertTrue(httpUrl is ApiResult.Failure && httpUrl.error is ApiError.Validation)
        val blankTitle = repo.submitProject(
            "p1",
            SubmitProjectRequest("  ", null, "https://exemplo.org/p"),
        )
        assertTrue(blankTitle is ApiResult.Failure && blankTitle.error is ApiError.Validation)
        val longTitle = repo.submitProject(
            "p1",
            SubmitProjectRequest("x".repeat(201), null, "https://exemplo.org/p"),
        )
        assertTrue(longTitle is ApiResult.Failure && longTitle.error is ApiError.Validation)
        assertEquals(0, calls)
    }
}
