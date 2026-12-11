package br.org.educacao.mobile.features.assessment.presentation

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.assessment.data.AnswerDraft
import br.org.educacao.mobile.features.assessment.data.AssessmentRepository
import br.org.educacao.mobile.features.assessment.data.Attempt
import br.org.educacao.mobile.features.assessment.data.AttemptAnswer
import br.org.educacao.mobile.features.assessment.data.AttemptQuestion
import br.org.educacao.mobile.features.assessment.data.AttemptOption
import br.org.educacao.mobile.features.assessment.data.QuizSummary
import br.org.educacao.mobile.features.assessment.data.SubmitAttemptRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class QuizViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val startedAt = "2026-12-11T10:00:00Z"
    private val startedAtEpoch = Instant.parse(startedAt).toEpochMilliseconds()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun summary() = QuizSummary(
        id = "q1",
        courseId = "c1",
        title = "Quiz 1",
        description = null,
        passingScore = 60.0,
        durationMinutes = 30,
        maxAttempts = 2,
        feedbackPolicy = "SCORE_ONLY",
        status = "PUBLISHED",
        questionCount = 2,
    )

    private fun attempt(status: String = "IN_PROGRESS", score: Double? = null) = Attempt(
        id = "a1",
        quizId = "q1",
        attemptNumber = 1,
        status = status,
        startedAt = startedAt,
        submittedAt = null,
        score = score,
        passed = null,
        late = false,
        manualPending = false,
        questions = listOf(
            AttemptQuestion(
                "qq1", 0, 10.0, "Quanto é 2+2?", "SINGLE_CHOICE",
                listOf(AttemptOption("o1", "4"), AttemptOption("o2", "5")),
            ),
            AttemptQuestion(
                "qq2", 1, 10.0, "Marque os pares", "MULTIPLE_CHOICE",
                listOf(AttemptOption("o3", "2"), AttemptOption("o4", "3")),
            ),
        ),
        answers = emptyList(),
    )

    private class FakeRepository(
        var summaryResult: ApiResult<QuizSummary> = ApiResult.Success(
            QuizSummary("q1", "c1", "Quiz 1", null, 60.0, 30, 2, "SCORE_ONLY", "PUBLISHED", 2),
        ),
        var startResult: ApiResult<Attempt> = ApiResult.Success(
            Attempt("a1", "q1", 1, "IN_PROGRESS", "2026-12-11T10:00:00Z", null, null, null, false, false, emptyList(), emptyList()),
        ),
        var submitResults: ArrayDeque<ApiResult<Attempt>> = ArrayDeque(),
    ) : AssessmentRepository {
        var submittedRequests = mutableListOf<SubmitAttemptRequest>()
        var submitCalls = 0

        override suspend fun quizSummary(quizId: String): ApiResult<QuizSummary> = summaryResult
        override suspend fun startAttempt(quizId: String): ApiResult<Attempt> = startResult
        override suspend fun attempt(attemptId: String): ApiResult<Attempt> = startResult
        override suspend fun submitAttempt(
            attemptId: String,
            request: SubmitAttemptRequest,
        ): ApiResult<Attempt> {
            submitCalls++
            submittedRequests.add(request)
            return submitResults.removeFirstOrNull()
                ?: ApiResult.Success(
                    Attempt("a1", "q1", 1, "GRADED", "2026-12-11T10:00:00Z", "2026-12-11T10:10:00Z", 100.0, true, false, false, emptyList(), emptyList()),
                )
        }
    }

    private fun viewModel(repo: FakeRepository, now: Long = startedAtEpoch) =
        QuizViewModel(repo, "q1", nowMillis = { now }, enableTicker = false)

    @Test
    fun initialLoadPopulatesSummaryAndRemainingIsNullBeforeStart() = runTest(testDispatcher) {
        val repo = FakeRepository(summaryResult = ApiResult.Success(summary()))
        val viewModel = viewModel(repo)
        advanceUntilIdle()
        assertEquals("Quiz 1", viewModel.state.value.summary?.title)
        assertNull(viewModel.state.value.attempt)
        assertNull(viewModel.state.value.remainingMillis)
        assertFalse(viewModel.state.value.loginRequired)
    }

    @Test
    fun loadFailureUnauthorizedSetsLoginRequired() = runTest(testDispatcher) {
        val repo = FakeRepository(summaryResult = ApiResult.Failure(ApiError.Unauthorized))
        val viewModel = viewModel(repo)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loginRequired)
        assertEquals(ApiError.Unauthorized, viewModel.state.value.error)
    }

    @Test
    fun startLoadsAttemptAndRemainingFromServerStartedAt() = runTest(testDispatcher) {
        val repo = FakeRepository(
            summaryResult = ApiResult.Success(summary()),
            startResult = ApiResult.Success(attempt()),
        )
        val viewModel = viewModel(repo)
        advanceUntilIdle()
        viewModel.start()
        advanceUntilIdle()
        assertEquals("IN_PROGRESS", viewModel.state.value.attempt?.status)
        assertEquals(30 * 60_000L, viewModel.state.value.remainingMillis)
    }

    @Test
    fun selectOptionReplacesForSingleChoiceAndTogglesForMultiple() = runTest(testDispatcher) {
        val repo = FakeRepository(
            summaryResult = ApiResult.Success(summary()),
            startResult = ApiResult.Success(attempt()),
        )
        val viewModel = viewModel(repo)
        advanceUntilIdle()
        viewModel.start()
        advanceUntilIdle()
        viewModel.selectOption("qq1", "o1")
        viewModel.selectOption("qq1", "o2")
        assertEquals(listOf("o2"), viewModel.state.value.drafts["qq1"]?.selectedOptionIds)
        viewModel.selectOption("qq2", "o3")
        viewModel.selectOption("qq2", "o4")
        viewModel.selectOption("qq2", "o3")
        assertEquals(listOf("o4"), viewModel.state.value.drafts["qq2"]?.selectedOptionIds)
    }

    @Test
    fun resumeSeedsDraftsFromServerAnswers() = runTest(testDispatcher) {
        val resumed = attempt().copy(
            answers = listOf(AttemptAnswer("qq1", listOf("o1"), null, null, null, null)),
        )
        val repo = FakeRepository(
            summaryResult = ApiResult.Success(summary()),
            startResult = ApiResult.Success(resumed),
        )
        val viewModel = viewModel(repo)
        advanceUntilIdle()
        viewModel.resume("a1")
        advanceUntilIdle()
        assertEquals(
            AnswerDraft(listOf("o1"), ""),
            viewModel.state.value.drafts["qq1"],
        )
    }

    @Test
    fun submitSuccessUpdatesAttemptAndNetworkFailureKeepsDraftsForRetry() = runTest(testDispatcher) {
        val repo = FakeRepository(
            summaryResult = ApiResult.Success(summary()),
            startResult = ApiResult.Success(attempt()),
            submitResults = ArrayDeque(
                listOf(
                    ApiResult.Failure(ApiError.Network),
                    ApiResult.Success(attempt(status = "GRADED", score = 100.0)),
                ),
            ),
        )
        val viewModel = viewModel(repo)
        advanceUntilIdle()
        viewModel.start()
        advanceUntilIdle()
        viewModel.selectOption("qq1", "o1")
        viewModel.submit()
        advanceUntilIdle()
        assertEquals(ApiError.Network, viewModel.state.value.submitError)
        assertEquals("IN_PROGRESS", viewModel.state.value.attempt?.status)
        assertEquals(listOf("o1"), viewModel.state.value.drafts["qq1"]?.selectedOptionIds)
        viewModel.submit()
        advanceUntilIdle()
        assertNull(viewModel.state.value.submitError)
        assertEquals("GRADED", viewModel.state.value.attempt?.status)
        assertEquals(100.0, viewModel.state.value.attempt?.score)
        assertEquals(2, repo.submitCalls)
        assertEquals(repo.submittedRequests.first(), repo.submittedRequests.last())
    }

    @Test
    fun expiredTimerAutoSubmits() = runTest(testDispatcher) {
        val repo = FakeRepository(
            summaryResult = ApiResult.Success(summary()),
            startResult = ApiResult.Success(attempt()),
        )
        val expiredNow = startedAtEpoch + 31 * 60_000L
        val viewModel = QuizViewModel(repo, "q1", nowMillis = { expiredNow }, enableTicker = false)
        advanceUntilIdle()
        viewModel.start()
        advanceUntilIdle()
        viewModel.refreshRemaining()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.expired)
        assertEquals(1, repo.submitCalls)
        assertEquals("GRADED", viewModel.state.value.attempt?.status)
    }
}
