package br.org.educacao.mobile.features.tutor.data

import br.org.educacao.mobile.core.config.AppConfig
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.createHttpClient
import br.org.educacao.mobile.core.network.userMessage
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TutorRepositoryTest {

    private val noToken = AccessTokenProvider { null }
    private val withToken = AccessTokenProvider { "token-de-teste" }

    private fun MockRequestHandleScope.json(
        content: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ) = respond(content, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private fun conversationJson() =
        """{"id":"conv1","courseId":"curso1","lessonId":"aula1","title":"Dúvida","status":"ACTIVE","createdAt":"2026-12-11T12:00:00Z","updatedAt":"2026-12-11T12:05:00Z"}"""

    private fun problemJson(code: String, status: Int) =
        """{"type":"about:blank","title":"Erro","status":$status,"detail":"detalhe","code":"$code","traceId":"trace-1"}"""

    @Test
    fun everythingRequiresAuthWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorTutorRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }),
            noToken,
        )
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.createConversation("curso1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.listConversations())
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.conversation("conv1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.deleteConversation("conv1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.history("conv1"))
        assertEquals(ApiResult.Failure(ApiError.Unauthorized), repo.usage())
        assertEquals(
            ApiResult.Failure(ApiError.Unauthorized),
            repo.sendMessage("conv1", "oi?", TutorAction.ASK, "chave-1") {},
        )
        assertEquals(0, calls)
    }

    @Test
    fun createConversationPostsRealPayloadWithBearer() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("/api/v1/ai/conversations", request.url.encodedPath)
                    assertEquals("Bearer token-de-teste", request.headers[HttpHeaders.Authorization])
                    val body = (request.body as TextContent).text
                    assertTrue(body.contains("\"courseId\":\"curso1\""))
                    assertTrue(body.contains("\"lessonId\":\"aula1\""))
                    json(conversationJson(), HttpStatusCode.Created)
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.createConversation("curso1", "aula1", "Dúvida")
        assertTrue(result is ApiResult.Success)
        assertEquals("conv1", result.value.id)
        assertEquals("ACTIVE", result.value.status)
    }

    @Test
    fun createConversationWithoutAccessMapsProblemForbidden() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { json(problemJson("forbidden", 403), HttpStatusCode.Forbidden) },
                withToken,
            ),
            withToken,
        )
        val result = repo.createConversation("curso1")
        assertEquals(
            ApiResult.Failure(ApiError.Problem(403, "forbidden", "trace-1")),
            result,
        )
    }

    @Test
    fun listAndDeleteConversation() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    when (request.method) {
                        HttpMethod.Get -> {
                            assertEquals("/api/v1/ai/conversations", request.url.encodedPath)
                            assertEquals("20", request.url.parameters["limit"])
                            json("[${conversationJson()}]")
                        }
                        HttpMethod.Delete -> {
                            assertEquals(
                                "/api/v1/ai/conversations/conv1",
                                request.url.encodedPath,
                            )
                            respond("", HttpStatusCode.NoContent)
                        }
                        else -> error("método inesperado")
                    }
                },
                withToken,
            ),
            withToken,
        )
        val list = repo.listConversations()
        assertTrue(list is ApiResult.Success)
        assertEquals(1, list.value.size)
        assertEquals(ApiResult.Success(Unit), repo.deleteConversation("conv1"))
    }

    @Test
    fun historyParsesCitationsAndCursor() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(
                        "/api/v1/ai/conversations/conv1/messages",
                        request.url.encodedPath,
                    )
                    assertEquals("cursor-opaco", request.url.parameters["cursor"])
                    json(
                        """{"messages":[{"id":"m1","role":"USER","content":"oi?","status":"COMPLETED","provider":null,"model":null,"citations":[],"createdAt":"2026-12-11T12:00:00Z"},{"id":"m2","role":"ASSISTANT","content":"resposta","status":"COMPLETED","provider":"offline-extractive","model":"none","citations":[{"citationId":"cit1","materialId":"mat1","revision":2,"locator":"p. 3","revoked":true}],"createdAt":"2026-12-11T12:00:05Z"}],"nextCursor":null}""",
                    )
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.history("conv1", cursor = "cursor-opaco")
        assertTrue(result is ApiResult.Success)
        assertEquals(null, result.value.nextCursor)
        val assistant = result.value.messages[1]
        assertEquals("offline-extractive", assistant.provider)
        assertTrue(assistant.citations.first().revoked)
        assertEquals("p. 3", assistant.citations.first().locator)
        assertEquals(2, assistant.citations.first().revision)
    }

    @Test
    fun usageParsesQuotaAndFallback() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals("/api/v1/ai/me/usage", request.url.encodedPath)
                    json(
                        """{"periodStart":"2026-12-11T00:00:00Z","periodEnd":"2026-12-12T00:00:00Z","requestsUsed":3,"requestBudget":50,"tokensUsed":1200,"tokenBudget":100000,"estimatedCostMicros":0,"provider":"offline-extractive","model":"none","fallback":true}""",
                    )
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.usage()
        assertTrue(result is ApiResult.Success)
        assertEquals(3L, result.value.requestsUsed)
        assertTrue(result.value.fallback)
    }

    @Test
    fun sendMessageStreamsEventsInOrder() = runTest {
        val sse = """
            event: metadata
            data: {"conversationId":"conv1","userMessageId":"m1","provider":"offline-extractive","model":"none","fallback":true,"sourceCount":1,"replayed":false}

            event: delta
            data: {"text":"Resposta "}

            event: delta
            data: {"text":"com fonte."}

            event: citation
            data: {"citationId":"cit1","materialId":"mat1","revision":1,"locator":"seção 2","revoked":false}

            event: done
            data: {"assistantMessageId":"m2","status":"COMPLETED","promptTokens":10,"completionTokens":5,"estimatedCostMicros":0}

        """.trimIndent()
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals(
                        "/api/v1/ai/conversations/conv1/messages",
                        request.url.encodedPath,
                    )
                    assertTrue(
                        request.headers[HttpHeaders.Accept]?.contains("text/event-stream") == true,
                    )
                    val body = (request.body as TextContent).text
                    assertTrue(body.contains("\"action\":\"EXPLAIN\""))
                    assertTrue(body.contains("\"idempotencyKey\":\"chave-1\""))
                    respond(
                        sse,
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "text/event-stream"),
                    )
                },
                withToken,
            ),
            withToken,
        )
        val events = mutableListOf<TutorStreamEvent>()
        val result = repo.sendMessage("conv1", "explique", TutorAction.EXPLAIN, "chave-1") {
            events += it
        }
        assertEquals(ApiResult.Success(Unit), result)
        assertEquals(5, events.size)
        val metadata = events[0] as TutorStreamEvent.Metadata
        assertTrue(metadata.fallback)
        assertEquals(1, metadata.sourceCount)
        assertEquals("Resposta ", (events[1] as TutorStreamEvent.Delta).text)
        assertEquals("cit1", (events[3] as TutorStreamEvent.Citation).citation.citationId)
        assertEquals("COMPLETED", (events[4] as TutorStreamEvent.Done).status)
    }

    @Test
    fun sendMessageErrorEventAfterStreamStart() = runTest {
        val sse = """
            event: metadata
            data: {"conversationId":"conv1","userMessageId":"m1","provider":"p","model":"m","fallback":false,"sourceCount":0,"replayed":false}

            event: error
            data: {"code":"unavailable","message":"Serviço indisponível"}

        """.trimIndent()
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine {
                    respond(
                        sse,
                        HttpStatusCode.OK,
                        headersOf(HttpHeaders.ContentType, "text/event-stream"),
                    )
                },
                withToken,
            ),
            withToken,
        )
        val events = mutableListOf<TutorStreamEvent>()
        val result = repo.sendMessage("conv1", "oi?", TutorAction.ASK, "chave-1") { events += it }
        assertEquals(ApiResult.Success(Unit), result)
        val error = events.last() as TutorStreamEvent.Error
        assertEquals("unavailable", error.code)
        assertEquals(0, (events.first() as TutorStreamEvent.Metadata).sourceCount)
    }

    @Test
    fun quotaExceededBeforeStreamMapsProblem429() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine {
                    json(problemJson("quota_exceeded", 429), HttpStatusCode.TooManyRequests)
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.sendMessage("conv1", "oi?", TutorAction.ASK, "chave-1") {}
        assertEquals(
            ApiResult.Failure(ApiError.Problem(429, "quota_exceeded", "trace-1")),
            result,
        )
        assertTrue((result as ApiResult.Failure).error.userMessage().contains("Limite diário"))
    }

    @Test
    fun queueFullBeforeStreamMapsProblem503() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine {
                    json(problemJson("queue_full", 503), HttpStatusCode.ServiceUnavailable)
                },
                withToken,
            ),
            withToken,
        )
        val result = repo.sendMessage("conv1", "oi?", TutorAction.ASK, "chave-1") {}
        assertEquals(
            ApiResult.Failure(ApiError.Problem(503, "queue_full", "trace-1")),
            result,
        )
    }

    @Test
    fun otherUserConversationIs404Problem() = runTest {
        val repo = KtorTutorRepository(
            createHttpClient(
                AppConfig.default(),
                MockEngine { json(problemJson("not_found", 404), HttpStatusCode.NotFound) },
                withToken,
            ),
            withToken,
        )
        assertEquals(
            ApiResult.Failure(ApiError.Problem(404, "not_found", "trace-1")),
            repo.conversation("de-outro"),
        )
    }

    @Test
    fun invalidContentRejectedWithoutNetworkCall() = runTest {
        var calls = 0
        val repo = KtorTutorRepository(
            createHttpClient(AppConfig.default(), MockEngine { calls++; json("{}") }, withToken),
            withToken,
        )
        val blank = repo.sendMessage("conv1", "   ", TutorAction.ASK, "chave-1") {}
        assertTrue(blank is ApiResult.Failure && blank.error is ApiError.Validation)
        val tooLong = repo.sendMessage(
            "conv1", "a".repeat(MAX_TUTOR_CONTENT_LENGTH + 1), TutorAction.ASK, "chave-1",
        ) {}
        assertTrue(tooLong is ApiResult.Failure && tooLong.error is ApiError.Validation)
        assertEquals(0, calls)
    }

    @Test
    fun fallbackLabelNeverPresentsOfflineAsRealModel() {
        assertEquals(
            "Resposta offline extrativa (sem modelo de IA)",
            tutorProviderLabel("offline-extractive", "none", fallback = true),
        )
        assertEquals("provedor · modelo-x", tutorProviderLabel("provedor", "modelo-x", false))
        assertEquals(null, tutorProviderLabel(null, null, false))
    }
}
