package br.org.educacao.mobile.features.assessment.data

import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * DTOs de avaliação (E06), campo a campo com o education-service
 * (AssessmentResponses) e o openapi.yaml.
 *
 * A visão do aluno NUNCA inclui gabarito: as opções de [AttemptQuestion]
 * não têm campo `correct` (o backend sempre o serializa como null para o
 * aluno) e `correct`/`score`/`feedback` de [AttemptAnswer] só vêm
 * preenchidos com feedbackPolicy FULL após a correção. Nenhum cálculo de
 * nota é feito no cliente: nota, aprovação e prazo são do servidor.
 */
@Serializable
data class QuizSummary(
    val id: String,
    val courseId: String,
    val title: String,
    val description: String? = null,
    val passingScore: Double,
    val durationMinutes: Int? = null,
    val maxAttempts: Int? = null,
    val feedbackPolicy: String,
    val status: String,
    val questionCount: Int = 0,
)

/** Opção da questão na visão do aluno: sem `correct`, por construção. */
@Serializable
data class AttemptOption(
    val id: String,
    val text: String,
    val position: Int = 0,
)

@Serializable
data class AttemptQuestion(
    val questionId: String,
    val position: Int = 0,
    val points: Double = 0.0,
    val statement: String,
    val type: String,
    val options: List<AttemptOption> = emptyList(),
)

@Serializable
data class AttemptAnswer(
    val questionId: String,
    val selectedOptionIds: List<String> = emptyList(),
    val answerText: String? = null,
    /** Só com feedbackPolicy FULL após a correção; null nos demais casos. */
    val correct: Boolean? = null,
    /** Fração 0..1 dos pontos; só com FULL após a correção. */
    val score: Double? = null,
    val feedback: String? = null,
)

@Serializable
data class Attempt(
    val id: String,
    val quizId: String,
    val attemptNumber: Int,
    val status: String,
    val startedAt: String,
    val submittedAt: String? = null,
    /** Nota total 0..100; null com correção manual pendente ou policy NONE. */
    val score: Double? = null,
    val passed: Boolean? = null,
    val late: Boolean = false,
    /** Verdadeiro enquanto o status é SUBMITTED (aguarda correção manual). */
    val manualPending: Boolean = false,
    val questions: List<AttemptQuestion> = emptyList(),
    val answers: List<AttemptAnswer> = emptyList(),
)

@Serializable
data class SubmitAnswerRequest(
    val questionId: String,
    val selectedOptionIds: List<String>? = null,
    val answerText: String? = null,
)

@Serializable
data class SubmitAttemptRequest(
    val answers: List<SubmitAnswerRequest> = emptyList(),
)

/** Limite do backend (SubmitAttemptRequest.answerText @Size(max = 10000)). */
const val MAX_ANSWER_TEXT_LENGTH = 10000

/** Rascunho local da resposta; sobrevive à perda de rede até o envio. */
data class AnswerDraft(
    val selectedOptionIds: List<String> = emptyList(),
    val answerText: String = "",
)

/**
 * Timer da tentativa, sincronizado com o servidor: o prazo é
 * `startedAt + durationMinutes` do backend, nunca o relógio local de
 * início. Sem `durationMinutes` não há timer. `startedAt` inválido
 * desliga o timer em vez de inventar um prazo.
 */
object AttemptTimer {

    fun remainingMillis(startedAt: String, durationMinutes: Int?, nowMillis: Long): Long? {
        if (durationMinutes == null) return null
        val start = runCatching { Instant.parse(startedAt).toEpochMilliseconds() }.getOrNull()
            ?: return null
        return start + durationMinutes * 60_000L - nowMillis
    }

    fun nowMillis(): Long = Clock.System.now().toEpochMilliseconds()

    /** "mm:ss", ou "h:mm:ss" acima de uma hora; nunca negativo. */
    fun formatRemaining(remainingMillis: Long): String {
        val totalSeconds = maxOf(0L, remainingMillis / 1000)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "$hours:${pad2(minutes)}:${pad2(seconds)}"
        } else {
            "${pad2(minutes)}:${pad2(seconds)}"
        }
    }

    private fun pad2(value: Long): String = if (value < 10) "0$value" else "$value"
}
