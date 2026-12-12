package br.org.educacao.mobile.features.tutor.data

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.bodyChecked
import br.org.educacao.mobile.core.network.checkSuccess
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.timeout
import io.ktor.client.request.accept
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import io.ktor.utils.io.readLine
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * Tutor contextual (A02-A04). Tudo exige autenticação: sem token (M02
 * pendente), devolve [ApiError.Unauthorized] sem tocar na rede. O Bearer é
 * injetado pelo interceptor do [HttpClient]; nenhuma chave do provedor
 * existe no app e nada de conteúdo/token é logado aqui.
 */
interface TutorRepository {
    suspend fun createConversation(
        courseId: String,
        lessonId: String? = null,
        title: String? = null,
    ): ApiResult<TutorConversation>

    suspend fun listConversations(limit: Int = 20): ApiResult<List<TutorConversation>>

    suspend fun conversation(conversationId: String): ApiResult<TutorConversation>

    suspend fun deleteConversation(conversationId: String): ApiResult<Unit>

    /** Página cronológica; [cursor] opaco busca mensagens mais antigas. */
    suspend fun history(
        conversationId: String,
        limit: Int = 20,
        cursor: String? = null,
    ): ApiResult<TutorHistoryPage>

    suspend fun usage(): ApiResult<TutorUsage>

    /**
     * Envia a pergunta e entrega os eventos SSE em ordem via [onEvent].
     * Erros antes do stream (400/403/404/429/503) viram [ApiResult.Failure]
     * com Problem Details; falha após o início chega como
     * [TutorStreamEvent.Error]. Cancelar a coroutine desconecta o stream e
     * o backend marca a resposta como INCOMPLETE.
     */
    suspend fun sendMessage(
        conversationId: String,
        content: String,
        action: TutorAction = TutorAction.ASK,
        idempotencyKey: String,
        onEvent: suspend (TutorStreamEvent) -> Unit,
    ): ApiResult<Unit>
}

class KtorTutorRepository(
    private val client: HttpClient,
    private val tokenProvider: AccessTokenProvider,
) : TutorRepository {

    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun requireAuth(): ApiResult<Nothing>? =
        if (tokenProvider.accessToken() == null) {
            ApiResult.Failure(ApiError.Unauthorized)
        } else {
            null
        }

    override suspend fun createConversation(
        courseId: String,
        lessonId: String?,
        title: String?,
    ): ApiResult<TutorConversation> {
        if (courseId.isBlank()) {
            return ApiResult.Failure(ApiError.Validation("Informe o curso da conversa."))
        }
        if (title != null && title.length > MAX_TUTOR_TITLE_LENGTH) {
            return ApiResult.Failure(
                ApiError.Validation("Título com no máximo $MAX_TUTOR_TITLE_LENGTH caracteres."),
            )
        }
        requireAuth()?.let { return it }
        return runTutorApi {
            client.post("/api/v1/ai/conversations") {
                contentType(ContentType.Application.Json)
                setBody(CreateConversationRequest(courseId, lessonId, title))
            }.bodyChecked()
        }
    }

    override suspend fun listConversations(limit: Int): ApiResult<List<TutorConversation>> {
        requireAuth()?.let { return it }
        return runTutorApi {
            client.get("/api/v1/ai/conversations") {
                parameter("limit", limit.coerceIn(1, 100))
            }.bodyChecked()
        }
    }

    override suspend fun conversation(conversationId: String): ApiResult<TutorConversation> {
        requireAuth()?.let { return it }
        return runTutorApi {
            client.get("/api/v1/ai/conversations/$conversationId").bodyChecked()
        }
    }

    override suspend fun deleteConversation(conversationId: String): ApiResult<Unit> {
        requireAuth()?.let { return it }
        return runTutorApi {
            client.delete("/api/v1/ai/conversations/$conversationId").checkSuccess()
        }
    }

    override suspend fun history(
        conversationId: String,
        limit: Int,
        cursor: String?,
    ): ApiResult<TutorHistoryPage> {
        requireAuth()?.let { return it }
        return runTutorApi {
            client.get("/api/v1/ai/conversations/$conversationId/messages") {
                parameter("limit", limit.coerceIn(1, 100))
                if (cursor != null) parameter("cursor", cursor)
            }.bodyChecked()
        }
    }

    override suspend fun usage(): ApiResult<TutorUsage> {
        requireAuth()?.let { return it }
        return runTutorApi {
            client.get("/api/v1/ai/me/usage").bodyChecked()
        }
    }

    override suspend fun sendMessage(
        conversationId: String,
        content: String,
        action: TutorAction,
        idempotencyKey: String,
        onEvent: suspend (TutorStreamEvent) -> Unit,
    ): ApiResult<Unit> {
        if (content.isBlank()) {
            return ApiResult.Failure(ApiError.Validation("Escreva uma pergunta para o tutor."))
        }
        if (content.length > MAX_TUTOR_CONTENT_LENGTH) {
            return ApiResult.Failure(
                ApiError.Validation("Pergunta com no máximo $MAX_TUTOR_CONTENT_LENGTH caracteres."),
            )
        }
        if (idempotencyKey.isBlank() ||
            idempotencyKey.length > MAX_TUTOR_IDEMPOTENCY_KEY_LENGTH
        ) {
            return ApiResult.Failure(ApiError.Validation("Chave de idempotência inválida."))
        }
        requireAuth()?.let { return it }
        return runTutorApi {
            client.preparePost("/api/v1/ai/conversations/$conversationId/messages") {
                contentType(ContentType.Application.Json)
                accept(ContentType.Text.EventStream)
                timeout { requestTimeoutMillis = SSE_REQUEST_TIMEOUT_MILLIS }
                setBody(SendTutorMessageRequest(content, action.name, idempotencyKey))
            }.execute { response ->
                if (!response.status.isSuccess()) throw ProblemException(problemError(response))
                val parser = SseParser()
                val channel = response.bodyAsChannel()
                while (true) {
                    val line = channel.readLine() ?: break
                    for (raw in parser.feed(line + "\n")) {
                        decodeEvent(raw)?.let { onEvent(it) }
                    }
                }
                for (raw in parser.finish()) {
                    decodeEvent(raw)?.let { onEvent(it) }
                }
            }
        }
    }

    private fun decodeEvent(raw: RawSseEvent): TutorStreamEvent? =
        when (raw.name) {
            "metadata" -> json.decodeFromString<MetadataEventDto>(raw.data).let {
                TutorStreamEvent.Metadata(
                    it.conversationId, it.userMessageId, it.provider, it.model,
                    it.fallback, it.sourceCount, it.replayed,
                )
            }
            "delta" -> TutorStreamEvent.Delta(json.decodeFromString<DeltaEventDto>(raw.data).text)
            "citation" -> TutorStreamEvent.Citation(
                json.decodeFromString<TutorCitation>(raw.data),
            )
            "done" -> json.decodeFromString<DoneEventDto>(raw.data).let {
                TutorStreamEvent.Done(
                    it.assistantMessageId, it.status, it.promptTokens,
                    it.completionTokens, it.estimatedCostMicros,
                )
            }
            "error" -> json.decodeFromString<ErrorEventDto>(raw.data).let {
                TutorStreamEvent.Error(it.code, it.message)
            }
            else -> null
        }

    /**
     * Como o runApi comum, mas lê o Problem Details de erros HTTP para
     * preservar `code`/`traceId` (429 quota_exceeded, 503 queue_full).
     * O status é validado antes de desserializar o corpo de sucesso
     * (bodyChecked), então erro nunca vira exceção de conversão.
     */
    private suspend fun <T> runTutorApi(block: suspend () -> T): ApiResult<T> =
        try {
            ApiResult.Success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: ProblemException) {
            ApiResult.Failure(e.error)
        } catch (e: HttpRequestTimeoutException) {
            ApiResult.Failure(ApiError.Timeout)
        } catch (e: ResponseException) {
            ApiResult.Failure(problemError(e.response))
        } catch (e: kotlinx.serialization.SerializationException) {
            ApiResult.Failure(ApiError.Serialization)
        } catch (e: ContentConvertException) {
            ApiResult.Failure(ApiError.Serialization)
        } catch (e: kotlinx.io.IOException) {
            ApiResult.Failure(ApiError.Network)
        } catch (_: Exception) {
            ApiResult.Failure(ApiError.Unknown)
        }

    private suspend fun problemError(response: HttpResponse): ApiError {
        val problem = runCatching {
            json.decodeFromString<ProblemDetailDto>(response.bodyAsText())
        }.getOrNull()
        return when {
            response.status == HttpStatusCode.Unauthorized -> ApiError.Unauthorized
            problem?.code != null ->
                ApiError.Problem(response.status.value, problem.code, problem.traceId)
            response.status == HttpStatusCode.Forbidden -> ApiError.Forbidden
            else -> ApiError.Http(response.status.value)
        }
    }

    /** Carrega o Problem Details já lido dentro do execute do stream. */
    private class ProblemException(val error: ApiError) : Exception()

    private companion object {
        /** Backend encerra o SSE em 120s; a folga evita timeout do cliente antes. */
        const val SSE_REQUEST_TIMEOUT_MILLIS = 130_000L
    }
}
