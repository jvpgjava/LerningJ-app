package br.org.educacao.mobile.features.tutor.data

import kotlinx.serialization.Serializable

/**
 * DTOs do tutor (A02-A04), campo a campo com o ai-service
 * (AiRequests/AiResponses, TutorUseCase) e o openapi.yaml. UUIDs e Instants
 * são Strings (UUID serializado como string, Instant como ISO-8601).
 * Nenhuma chave do provedor existe no app: provider/model são apenas
 * rótulos informados pelo backend.
 */
const val MAX_TUTOR_CONTENT_LENGTH = 4000
const val MAX_TUTOR_TITLE_LENGTH = 200
const val MAX_TUTOR_IDEMPOTENCY_KEY_LENGTH = 128

enum class TutorAction {
    ASK,
    EXPLAIN,
    SUMMARIZE,
    EXAMPLE,
}

@Serializable
data class TutorConversation(
    val id: String,
    val courseId: String,
    val lessonId: String? = null,
    val title: String? = null,
    val status: String,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class TutorCitation(
    val citationId: String,
    val materialId: String,
    val revision: Int,
    val locator: String,
    val revoked: Boolean,
)

@Serializable
data class TutorMessage(
    val id: String,
    val role: String,
    val content: String,
    val status: String,
    val provider: String? = null,
    val model: String? = null,
    val citations: List<TutorCitation> = emptyList(),
    val createdAt: String,
)

@Serializable
data class TutorHistoryPage(
    val messages: List<TutorMessage> = emptyList(),
    val nextCursor: String? = null,
)

@Serializable
data class TutorUsage(
    val periodStart: String,
    val periodEnd: String,
    val requestsUsed: Long,
    val requestBudget: Long,
    val tokensUsed: Long,
    val tokenBudget: Long,
    val estimatedCostMicros: Long,
    val provider: String,
    val model: String,
    val fallback: Boolean,
)

@Serializable
data class CreateConversationRequest(
    val courseId: String,
    val lessonId: String? = null,
    val title: String? = null,
)

@Serializable
data class SendTutorMessageRequest(
    val content: String,
    val action: String? = null,
    val idempotencyKey: String? = null,
)

/** Eventos SSE do POST de mensagem, na ordem do backend. */
sealed interface TutorStreamEvent {
    data class Metadata(
        val conversationId: String,
        val userMessageId: String,
        val provider: String,
        val model: String,
        val fallback: Boolean,
        val sourceCount: Int,
        val replayed: Boolean,
    ) : TutorStreamEvent

    data class Delta(val text: String) : TutorStreamEvent

    data class Citation(val citation: TutorCitation) : TutorStreamEvent

    data class Done(
        val assistantMessageId: String,
        val status: String,
        val promptTokens: Int,
        val completionTokens: Int,
        val estimatedCostMicros: Long,
    ) : TutorStreamEvent

    /** Falha após o início do stream (evento `error` do backend). */
    data class Error(val code: String, val message: String) : TutorStreamEvent
}

@Serializable
internal data class MetadataEventDto(
    val conversationId: String,
    val userMessageId: String,
    val provider: String,
    val model: String,
    val fallback: Boolean,
    val sourceCount: Int,
    val replayed: Boolean,
)

@Serializable
internal data class DeltaEventDto(val text: String)

@Serializable
internal data class DoneEventDto(
    val assistantMessageId: String,
    val status: String,
    val promptTokens: Int,
    val completionTokens: Int,
    val estimatedCostMicros: Long,
)

@Serializable
internal data class ErrorEventDto(val code: String, val message: String)

/** RFC 9457 Problem Details do backend, com `code` estável e `traceId`. */
@Serializable
internal data class ProblemDetailDto(
    val type: String? = null,
    val title: String? = null,
    val status: Int? = null,
    val detail: String? = null,
    val code: String? = null,
    val traceId: String? = null,
)

/** Rótulo honesto do provedor: fallback offline nunca é modelo real. */
fun tutorProviderLabel(provider: String?, model: String?, fallback: Boolean): String? =
    when {
        fallback -> "Resposta offline extrativa (sem modelo de IA)"
        provider == null -> null
        model == null || model == "none" -> provider
        else -> "$provider · $model"
    }
