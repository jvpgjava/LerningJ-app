package br.org.educacao.mobile.features.learning.data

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

class LearningRepositoryTest {

    private val noToken = AccessTokenProvider { null }
    private val withToken = AccessTokenProvider { "token-de-teste" }

    private fun MockRequestHandleScope.json(content: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(content, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun enrollmentJson() =
        """{"userId":"u1","courseId":"c1","courseSlug":"kotlin-basico","courseTitle":"Kotlin Básico","status":"ACTIVE","enrolledAt":"2026-12-11T10:00:00Z","completedAt":null,"progressPercent":25.0,"lastLessonId":"l1"}"""

    @Test
    fun withoutTokenEnrollmentReturnsUnauthorizedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorEnrollmentRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            noToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.enroll("c1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.myEnrollments())
        assertEquals(0, calls)
    }

    @Test
    fun enrollPostsAndParsesEnrollment() = runTest {
        val repo = KtorEnrollmentRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/api/v1/courses/c1/enrollments", request.url.encodedPath)
                    assertEquals("Bearer token-de-teste", request.headers[HttpHeaders.Authorization])
                    json(enrollmentJson(), HttpStatusCode.Created)
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.enroll("c1")
        assertTrue(result is ApiResult.Success)
        assertEquals("kotlin-basico", result.value.courseSlug)
        assertEquals(25.0, result.value.progressPercent)
        assertEquals("l1", result.value.lastLessonId)
    }

    @Test
    fun enrollOnNonPublishedCourseMapsToHttp409() = runTest {
        val repo = KtorEnrollmentRepository(
            createHttpClient(AppConfig.default(), MockEngine { respondError(HttpStatusCode.Conflict) }),
            withToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Http(409)), repo.enroll("c1"))
    }

    @Test
    fun saveProgressPutsPositionAndCompleted() = runTest {
        val repo = KtorLearningRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Put, request.method)
                    assertEquals("/api/v1/lessons/l1/progress", request.url.encodedPath)
                    json("""{"userId":"u1","lessonId":"l1","courseId":"c1","positionSeconds":120,"completed":true,"updatedAt":"2026-12-11T10:05:00Z"}""")
                },
            ),
            withToken,
        )
        val result = repo.saveProgress("l1", 120, true)
        assertTrue(result is ApiResult.Success)
        assertEquals(120, result.value.positionSeconds)
        assertTrue(result.value.completed)
    }

    @Test
    fun saveProgressTwiceIsIdempotentSamePayload() = runTest {
        var calls = 0
        val repo = KtorLearningRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine {
                    calls++
                    json("""{"userId":"u1","lessonId":"l1","courseId":"c1","positionSeconds":0,"completed":false,"updatedAt":"2026-12-11T10:05:00Z"}""")
                },
            ),
            withToken,
        )
        val first = repo.saveProgress("l1", 0, false)
        val second = repo.saveProgress("l1", 0, false)
        assertEquals(first, second)
        assertEquals(2, calls)
    }

    @Test
    fun noteLongerThan5000IsRejectedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorLearningRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            withToken,
        )
        val result = repo.createNote("l1", "x".repeat(5001))
        assertTrue(result is ApiResult.Failure && result.error is ApiError.Validation)
        assertEquals(0, calls)
    }

    @Test
    fun createNotePostsLessonIdAndContent() = runTest {
        val repo = KtorLearningRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/api/v1/me/notes", request.url.encodedPath)
                    json(
                        """{"id":"n1","lessonId":"l1","content":"Revisar generics","createdAt":"2026-12-11T10:06:00Z","updatedAt":"2026-12-11T10:06:00Z"}""",
                        HttpStatusCode.Created,
                    )
                },
            ),
            withToken,
        )
        val result = repo.createNote("l1", "Revisar generics")
        assertTrue(result is ApiResult.Success)
        assertEquals("Revisar generics", result.value.content)
    }

    @Test
    fun bookmarksRoundTrip() = runTest {
        val repo = KtorLearningRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    when (request.url.encodedPath) {
                        "/api/v1/me/bookmarks" -> when (request.method) {
                            HttpMethod.Post -> respond("", HttpStatusCode.Created)
                            HttpMethod.Get -> json("""["l1","l2"]""")
                            else -> respondError(HttpStatusCode.MethodNotAllowed)
                        }
                        "/api/v1/me/bookmarks/l1" -> respond("", HttpStatusCode.NoContent)
                        else -> respondError(HttpStatusCode.NotFound)
                    }
                },
            ),
            withToken,
        )
        assertEquals(ApiResult.Success(Unit), repo.addBookmark("l1"))
        val list = repo.bookmarks()
        assertTrue(list is ApiResult.Success)
        assertEquals(listOf("l1", "l2"), list.value)
        assertEquals(ApiResult.Success(Unit), repo.removeBookmark("l1"))
    }
}
