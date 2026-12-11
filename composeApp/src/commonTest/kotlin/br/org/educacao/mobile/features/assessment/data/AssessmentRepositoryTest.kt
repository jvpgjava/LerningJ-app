package br.org.educacao.mobile.features.assessment.data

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
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class AssessmentRepositoryTest {

    private val noToken = AccessTokenProvider { null }
    private val withToken = AccessTokenProvider { "token-de-teste" }

    private fun MockRequestHandleScope.json(content: String, status: HttpStatusCode = HttpStatusCode.OK) =
        respond(content, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun summaryJson() =
        """{"id":"q1","courseId":"c1","title":"Quiz 1","description":"Revisão","passingScore":60.0,"durationMinutes":30,"maxAttempts":2,"feedbackPolicy":"SCORE_ONLY","status":"PUBLISHED","questionCount":3}"""

    private fun attemptJson(status: String = "IN_PROGRESS", score: String = "null") =
        """{"id":"a1","quizId":"q1","attemptNumber":1,"status":"$status","startedAt":"2026-12-11T10:00:00Z","submittedAt":null,"score":$score,"passed":null,"late":false,"manualPending":false,"questions":[{"questionId":"qq1","position":0,"points":10.0,"statement":"Quanto é 2+2?","type":"SINGLE_CHOICE","options":[{"id":"o1","text":"4","position":0},{"id":"o2","text":"5","position":1}]}],"answers":[]}"""

    @Test
    fun withoutTokenReturnsUnauthorizedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorAssessmentRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            noToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.quizSummary("q1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.startAttempt("q1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.attempt("a1"))
        assertEquals(
            ApiResult.Failure(ApiError.Unauthorized),
            repo.submitAttempt("a1", SubmitAttemptRequest()),
        )
        assertEquals(0, calls)
    }

    @Test
    fun quizSummaryParsesRealBackendPayload() = runTest {
        val repo = KtorAssessmentRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Get, request.method)
                    assertEquals("/api/v1/quizzes/q1", request.url.encodedPath)
                    assertEquals("Bearer token-de-teste", request.headers[HttpHeaders.Authorization])
                    json(summaryJson())
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.quizSummary("q1")
        assertTrue(result is ApiResult.Success)
        assertEquals(3, result.value.questionCount)
        assertEquals(30, result.value.durationMinutes)
        assertEquals(2, result.value.maxAttempts)
        assertEquals("SCORE_ONLY", result.value.feedbackPolicy)
    }

    @Test
    fun startAttemptPostsAndParsesAttemptWithoutAnswerKey() = runTest {
        val repo = KtorAssessmentRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/api/v1/quizzes/q1/attempts", request.url.encodedPath)
                    json(attemptJson(), HttpStatusCode.Created)
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.startAttempt("q1")
        assertTrue(result is ApiResult.Success)
        assertEquals("2026-12-11T10:00:00Z", result.value.startedAt)
        assertEquals(1, result.value.questions.size)
        assertEquals("Quanto é 2+2?", result.value.questions.first().statement)
        assertEquals(2, result.value.questions.first().options.size)
        assertNull(result.value.score)
    }

    @Test
    fun startAttemptOnActiveAttemptMapsToHttp409() = runTest {
        val repo = KtorAssessmentRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { respondError(HttpStatusCode.Conflict) },
                withToken,
            ),
            withToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Http(409)), repo.startAttempt("q1"))
    }

    @Test
    fun submitPostsAnswersAndParsesGradedAttempt() = runTest {
        val repo = KtorAssessmentRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/api/v1/attempts/a1/submit", request.url.encodedPath)
                    json(attemptJson(status = "GRADED", score = "100.0"))
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.submitAttempt(
            "a1",
            SubmitAttemptRequest(
                listOf(SubmitAnswerRequest("qq1", listOf("o1"))),
            ),
        )
        assertTrue(result is ApiResult.Success)
        assertEquals("GRADED", result.value.status)
        assertEquals(100.0, result.value.score)
    }

    @Test
    fun answerTextLongerThan10000IsRejectedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorAssessmentRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            withToken,
        )
        val result = repo.submitAttempt(
            "a1",
            SubmitAttemptRequest(
                listOf(SubmitAnswerRequest("qq1", answerText = "x".repeat(10001))),
            ),
        )
        assertTrue(result is ApiResult.Failure && result.error is ApiError.Validation)
        assertEquals(0, calls)
    }

    @Test
    fun gradedAttemptFeedbackOnlyWhenPresent() = runTest {
        val gradedJson =
            """{"id":"a1","quizId":"q1","attemptNumber":1,"status":"GRADED","startedAt":"2026-12-11T10:00:00Z","submittedAt":"2026-12-11T10:10:00Z","score":50.0,"passed":false,"late":false,"manualPending":false,"questions":[],"answers":[{"questionId":"qq1","selectedOptionIds":["o2"],"answerText":null,"correct":false,"score":0.0,"feedback":"Revise a soma."}]}"""
        val repo = KtorAssessmentRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { json(gradedJson) },
                withToken,
            ),
            withToken,
        )
        val result = repo.attempt("a1")
        assertTrue(result is ApiResult.Success)
        val answer = result.value.answers.first()
        assertFalse(answer.correct!!)
        assertEquals(0.0, answer.score)
        assertEquals("Revise a soma.", answer.feedback)
        assertEquals(50.0, result.value.score)
        assertEquals(false, result.value.passed)
    }
}

class AttemptTimerTest {

    private val startedAt = "2026-12-11T10:00:00Z"
    private val startedAtEpoch = Instant.parse(startedAt).toEpochMilliseconds()

    @Test
    fun remainingCountsFromServerStartedAt() {
        assertEquals(
            30 * 60_000L,
            AttemptTimer.remainingMillis(startedAt, 30, startedAtEpoch),
        )
    }

    @Test
    fun remainingDecreasesWithElapsedTime() {
        assertEquals(
            20 * 60_000L,
            AttemptTimer.remainingMillis(startedAt, 30, startedAtEpoch + 10 * 60_000L),
        )
    }

    @Test
    fun remainingIsNegativeAfterDeadline() {
        assertEquals(
            -60_000L,
            AttemptTimer.remainingMillis(startedAt, 30, startedAtEpoch + 31 * 60_000L),
        )
    }

    @Test
    fun noDurationMeansNoTimer() {
        assertNull(AttemptTimer.remainingMillis("2026-12-11T10:00:00Z", null, 0L))
    }

    @Test
    fun invalidStartedAtDisablesTimerInsteadOfInventingDeadline() {
        assertNull(AttemptTimer.remainingMillis("não-é-data", 30, 0L))
    }

    @Test
    fun formatRemainingPadsMinutesAndSeconds() {
        assertEquals("30:00", AttemptTimer.formatRemaining(30 * 60_000L))
        assertEquals("09:05", AttemptTimer.formatRemaining(9 * 60_000L + 5_000L))
        assertEquals("00:00", AttemptTimer.formatRemaining(0L))
        assertEquals("00:00", AttemptTimer.formatRemaining(-1_000L))
        assertEquals("1:02:03", AttemptTimer.formatRemaining(3_723_000L))
    }
}
