package br.org.educacao.mobile.features.tutor.presentation

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.tutor.data.TutorAction
import br.org.educacao.mobile.features.tutor.data.TutorCitation
import br.org.educacao.mobile.features.tutor.data.TutorConversation
import br.org.educacao.mobile.features.tutor.data.TutorHistoryPage
import br.org.educacao.mobile.features.tutor.data.TutorMessage
import br.org.educacao.mobile.features.tutor.data.TutorRepository
import br.org.educacao.mobile.features.tutor.data.TutorStreamEvent
import br.org.educacao.mobile.features.tutor.data.TutorUsage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TutorViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun usageFixture() = TutorUsage(
        periodStart = "2026-12-11T00:00:00Z",
        periodEnd = "2026-12-12T00:00:00Z",
        requestsUsed = 1,
        requestBudget = 50,
        tokensUsed = 100,
        tokenBudget = 100000,
        estimatedCostMicros = 0,
        provider = "offline-extractive",
        model = "none",
        fallback = true,
    )

    private fun conversation() = TutorConversation(
        id = "conv1", courseId = "curso1", lessonId = null, title = "Dúvida",
        status = "ACTIVE", createdAt = "2026-12-11T12:00:00Z",
        updatedAt = "2026-12-11T12:00:00Z",
    )

    private class FakeRepository : TutorRepository {
        var createResult: ApiResult<TutorConversation> = ApiResult.Success(
            TutorConversation(
                "conv1", "curso1", null, null, "ACTIVE",
                "2026-12-11T12:00:00Z", "2026-12-11T12:00:00Z",
            ),
        )
        var listResult: ApiResult<List<TutorConversation>> = ApiResult.Success(emptyList())
        var historyPages = mutableMapOf<String?, ApiResult<TutorHistoryPage>>()
        var usageResult: ApiResult<TutorUsage> = ApiResult.Failure(ApiError.Unauthorized)
        var sendEvents: List<TutorStreamEvent> = emptyList()
        var sendResult: ApiResult<Unit> = ApiResult.Success(Unit)
        var sendDelayMillis: Long = 0
        val sentKeys = mutableListOf<String>()
        var createCalls = 0
        var deleted = mutableListOf<String>()

        override suspend fun createConversation(
            courseId: String,
            lessonId: String?,
            title: String?,
        ): ApiResult<TutorConversation> {
            createCalls++
            return createResult
        }

        override suspend fun listConversations(limit: Int) = listResult

        override suspend fun conversation(conversationId: String) = createResult

        override suspend fun deleteConversation(conversationId: String): ApiResult<Unit> {
            deleted += conversationId
            return ApiResult.Success(Unit)
        }

        override suspend fun history(
            conversationId: String,
            limit: Int,
            cursor: String?,
        ): ApiResult<TutorHistoryPage> =
            historyPages[cursor] ?: ApiResult.Success(TutorHistoryPage())

        override suspend fun usage() = usageResult

        override suspend fun sendMessage(
            conversationId: String,
            content: String,
            action: TutorAction,
            idempotencyKey: String,
            onEvent: suspend (TutorStreamEvent) -> Unit,
        ): ApiResult<Unit> {
            sentKeys += idempotencyKey
            for (event in sendEvents) {
                onEvent(event)
                if (sendDelayMillis > 0) delay(sendDelayMillis)
            }
            return sendResult
        }
    }

    private fun successEvents(sourceCount: Int = 1) = listOf(
        TutorStreamEvent.Metadata(
            "conv1", "m1", "offline-extractive", "none",
            fallback = true, sourceCount = sourceCount, replayed = false,
        ),
        TutorStreamEvent.Delta("Resposta "),
        TutorStreamEvent.Delta("final."),
        TutorStreamEvent.Citation(TutorCitation("cit1", "mat1", 1, "seção 2", revoked = false)),
        TutorStreamEvent.Done("m2", "COMPLETED", 10, 5, 0),
    )

    @Test
    fun noTokenShowsLoginRequired() = runTest(testDispatcher) {
        val repo = FakeRepository()
        val viewModel = TutorChatViewModel(repo, conversationId = "conv1")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loginRequired)

        val listViewModel = TutorConversationsViewModel(
            FakeRepository().apply {
                listResult = ApiResult.Failure(ApiError.Unauthorized)
            },
        )
        advanceUntilIdle()
        assertTrue(listViewModel.state.value.loginRequired)
    }

    @Test
    fun sendCreatesConversationLazilyAndStreamsAnswerWithCitation() = runTest(testDispatcher) {
        val repo = FakeRepository().apply {
            usageResult = ApiResult.Success(usageFixture())
            sendEvents = successEvents()
        }
        var keys = 0
        val viewModel = TutorChatViewModel(
            repo, courseId = "curso1", idempotencyKeyFactory = { "chave-${++keys}" },
        )
        advanceUntilIdle()
        assertEquals(0, repo.createCalls)
        viewModel.onDraftChange("Explique o tema")
        viewModel.onActionChange(TutorAction.EXPLAIN)
        viewModel.send()
        advanceUntilIdle()
        val state = viewModel.state.value
        assertEquals(1, repo.createCalls)
        assertEquals("conv1", state.conversationId)
        assertFalse(state.isStreaming)
        assertEquals("", state.draft)
        assertTrue(state.fallback)
        assertEquals(1, state.sourceCount)
        val assistant = state.messages.last()
        assertEquals("m2", assistant.id)
        assertEquals("Resposta final.", assistant.content)
        assertEquals("COMPLETED", assistant.status)
        assertEquals("cit1", assistant.citations.first().citationId)
        assertEquals(listOf("chave-1"), repo.sentKeys)
    }

    @Test
    fun noEvidenceIsExposedFromMetadata() = runTest(testDispatcher) {
        val repo = FakeRepository().apply {
            usageResult = ApiResult.Success(usageFixture())
            sendEvents = successEvents(sourceCount = 0)
        }
        val viewModel = TutorChatViewModel(repo, conversationId = "conv1")
        advanceUntilIdle()
        viewModel.onDraftChange("Pergunta sem fonte")
        viewModel.send()
        advanceUntilIdle()
        assertEquals(0, viewModel.state.value.sourceCount)
    }

    @Test
    fun quotaFailurePreservesDraftAndRetryReusesIdempotencyKey() = runTest(testDispatcher) {
        val repo = FakeRepository().apply {
            usageResult = ApiResult.Success(usageFixture())
            sendResult = ApiResult.Failure(ApiError.Problem(429, "quota_exceeded", "t1"))
        }
        var keys = 0
        val viewModel = TutorChatViewModel(
            repo, conversationId = "conv1", idempotencyKeyFactory = { "chave-${++keys}" },
        )
        advanceUntilIdle()
        viewModel.onDraftChange("Minha pergunta")
        viewModel.send()
        advanceUntilIdle()
        var state = viewModel.state.value
        assertEquals("Minha pergunta", state.draft)
        assertTrue(state.canRetry)
        assertEquals(ApiError.Problem(429, "quota_exceeded", "t1"), state.error)
        assertTrue(state.messages.isEmpty())

        repo.sendResult = ApiResult.Success(Unit)
        repo.sendEvents = successEvents()
        viewModel.retry()
        advanceUntilIdle()
        state = viewModel.state.value
        assertEquals(listOf("chave-1", "chave-1"), repo.sentKeys)
        assertEquals("", state.draft)
        assertEquals("COMPLETED", state.messages.last().status)
    }

    @Test
    fun stopCancelsStreamingAndMarksPartialIncomplete() = runTest(testDispatcher) {
        val repo = FakeRepository().apply {
            usageResult = ApiResult.Success(usageFixture())
            sendEvents = successEvents()
            sendDelayMillis = 1_000
        }
        val viewModel = TutorChatViewModel(repo, conversationId = "conv1")
        advanceUntilIdle()
        viewModel.onDraftChange("Pergunta longa")
        viewModel.send()
        runCurrent()
        assertTrue(viewModel.state.value.isStreaming)
        viewModel.stop()
        advanceUntilIdle()
        val state = viewModel.state.value
        assertFalse(state.isStreaming)
        assertTrue(state.cancelled)
        assertEquals("INCOMPLETE", state.messages.last().status)
    }

    @Test
    fun streamErrorEventMarksFailedAndAllowsRetry() = runTest(testDispatcher) {
        val repo = FakeRepository().apply {
            usageResult = ApiResult.Success(usageFixture())
            sendEvents = listOf(
                TutorStreamEvent.Metadata(
                    "conv1", "m1", "p", "m", fallback = false,
                    sourceCount = 0, replayed = false,
                ),
                TutorStreamEvent.Error("unavailable", "Serviço indisponível"),
            )
        }
        val viewModel = TutorChatViewModel(repo, conversationId = "conv1")
        advanceUntilIdle()
        viewModel.onDraftChange("Oi?")
        viewModel.send()
        advanceUntilIdle()
        val state = viewModel.state.value
        assertEquals("FAILED", state.messages.last().status)
        assertEquals(ApiError.Problem(503, "unavailable"), state.error)
        assertTrue(state.canRetry)
        assertEquals("Oi?", state.draft)
    }

    @Test
    fun historyLoadMorePrependsOlderPage() = runTest(testDispatcher) {
        fun message(id: String) = TutorMessage(
            id = id, role = "USER", content = id, status = "COMPLETED",
            createdAt = "2026-12-11T12:00:00Z",
        )
        val repo = FakeRepository().apply {
            usageResult = ApiResult.Success(usageFixture())
            historyPages[null] = ApiResult.Success(
                TutorHistoryPage(listOf(message("m3"), message("m4")), nextCursor = "c1"),
            )
            historyPages["c1"] = ApiResult.Success(
                TutorHistoryPage(listOf(message("m1"), message("m2")), nextCursor = null),
            )
        }
        val viewModel = TutorChatViewModel(repo, conversationId = "conv1")
        advanceUntilIdle()
        assertEquals(listOf("m3", "m4"), viewModel.state.value.messages.map { it.id })
        viewModel.loadMore()
        advanceUntilIdle()
        assertEquals(
            listOf("m1", "m2", "m3", "m4"),
            viewModel.state.value.messages.map { it.id },
        )
        assertEquals(null, viewModel.state.value.nextCursor)
    }

    @Test
    fun conversationsListDeleteAndUsage() = runTest(testDispatcher) {
        val repo = FakeRepository().apply {
            listResult = ApiResult.Success(listOf(conversation()))
            usageResult = ApiResult.Success(usageFixture())
        }
        val viewModel = TutorConversationsViewModel(repo)
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.conversations.size)
        assertEquals(1L, viewModel.state.value.usage?.requestsUsed)
        viewModel.delete("conv1")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.conversations.isEmpty())
        assertEquals(listOf("conv1"), repo.deleted)
    }
}
