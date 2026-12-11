package br.org.educacao.mobile.features.assessment.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.assessment.data.AnswerDraft
import br.org.educacao.mobile.features.assessment.data.AssessmentRepository
import br.org.educacao.mobile.features.assessment.data.Attempt
import br.org.educacao.mobile.features.assessment.data.AttemptTimer
import br.org.educacao.mobile.features.assessment.data.QuizSummary
import br.org.educacao.mobile.features.assessment.data.SubmitAnswerRequest
import br.org.educacao.mobile.features.assessment.data.SubmitAttemptRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class QuizUiState(
    val summary: QuizSummary? = null,
    val attempt: Attempt? = null,
    val drafts: Map<String, AnswerDraft> = emptyMap(),
    val remainingMillis: Long? = null,
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: ApiError? = null,
    val submitError: ApiError? = null,
    val loginRequired: Boolean = false,
    /** Prazo do servidor encerrado; o envio automático foi tentado. */
    val expired: Boolean = false,
)

/**
 * Fluxo do quiz do aluno: resumo (sem questões, sem gabarito) → início →
 * respostas com timer do servidor → envio → resultado com o feedback que
 * o backend autoriza (nota e acertos só conforme a feedbackPolicy).
 *
 * Perda de rede: as respostas ficam nos [QuizUiState.drafts] locais e o
 * envio pode ser repetido — o servidor é idempotente e devolve a tentativa
 * já enviada sem duplicar nota. Uma tentativa IN_PROGRESS pode ser
 * retomada com [resume], que recarrega as respostas já registradas.
 */
class QuizViewModel(
    private val repository: AssessmentRepository,
    private val quizId: String,
    private val nowMillis: () -> Long = AttemptTimer::nowMillis,
    private val enableTicker: Boolean = true,
) : ViewModel() {

    private val _state = MutableStateFlow(QuizUiState(isLoading = true))
    val state: StateFlow<QuizUiState> = _state.asStateFlow()

    private var tickerJob: Job? = null

    init {
        loadSummary()
    }

    fun loadSummary() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val result = repository.quizSummary(quizId)) {
                is ApiResult.Success -> _state.update {
                    it.copy(summary = result.value, isLoading = false)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        isLoading = false,
                        error = result.error,
                        loginRequired = result.error == ApiError.Unauthorized,
                    )
                }
            }
        }
    }

    fun start() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, submitError = null) }
            when (val result = repository.startAttempt(quizId)) {
                is ApiResult.Success -> {
                    onAttemptLoaded(result.value)
                    _state.update { it.copy(isLoading = false) }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        isLoading = false,
                        error = result.error,
                        loginRequired = result.error == ApiError.Unauthorized,
                    )
                }
            }
        }
    }

    /** Recarrega uma tentativa IN_PROGRESS (retomada após perda de rede). */
    fun resume(attemptId: String) {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            when (val result = repository.attempt(attemptId)) {
                is ApiResult.Success -> {
                    onAttemptLoaded(result.value)
                    _state.update { it.copy(isLoading = false) }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        isLoading = false,
                        error = result.error,
                        loginRequired = result.error == ApiError.Unauthorized,
                    )
                }
            }
        }
    }

    fun selectOption(questionId: String, optionId: String) {
        val question = _state.value.attempt?.questions?.firstOrNull { it.questionId == questionId }
            ?: return
        _state.update { state ->
            val current = state.drafts[questionId] ?: AnswerDraft()
            val selected = if (question.type == "MULTIPLE_CHOICE") {
                if (current.selectedOptionIds.contains(optionId)) {
                    current.selectedOptionIds - optionId
                } else {
                    current.selectedOptionIds + optionId
                }
            } else {
                listOf(optionId)
            }
            state.copy(drafts = state.drafts + (questionId to current.copy(selectedOptionIds = selected)))
        }
    }

    fun setAnswerText(questionId: String, text: String) {
        _state.update { state ->
            val current = state.drafts[questionId] ?: AnswerDraft()
            state.copy(drafts = state.drafts + (questionId to current.copy(answerText = text)))
        }
    }

    /** Envio manual; em falha de rede os rascunhos ficam e [submit] pode repetir. */
    fun submit() {
        val attempt = _state.value.attempt ?: return
        if (attempt.status != "IN_PROGRESS" || _state.value.isSubmitting) return
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, submitError = null) }
            when (val result = repository.submitAttempt(attempt.id, buildRequest())) {
                is ApiResult.Success -> {
                    tickerJob?.cancel()
                    _state.update {
                        it.copy(attempt = result.value, isSubmitting = false)
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isSubmitting = false, submitError = result.error)
                }
            }
        }
    }

    /**
     * Recalcula o restante a partir de `startedAt + durationMinutes` do
     * servidor. No prazo encerrado, envia automaticamente as respostas
     * atuais (o servidor marca a tentativa como atrasada, sem descartá-la).
     */
    fun refreshRemaining() {
        val attempt = _state.value.attempt ?: return
        if (attempt.status != "IN_PROGRESS") return
        val summary = _state.value.summary
        val remaining = AttemptTimer.remainingMillis(
            attempt.startedAt,
            summary?.durationMinutes,
            nowMillis(),
        )
        _state.update { it.copy(remainingMillis = remaining) }
        if (remaining != null && remaining <= 0) {
            _state.update { it.copy(expired = true) }
            submit()
        }
    }

    private fun onAttemptLoaded(attempt: Attempt) {
        val drafts = attempt.answers.associate { answer ->
            answer.questionId to AnswerDraft(answer.selectedOptionIds, answer.answerText ?: "")
        }
        _state.update {
            it.copy(
                attempt = attempt,
                drafts = drafts,
                remainingMillis = AttemptTimer.remainingMillis(
                    attempt.startedAt,
                    it.summary?.durationMinutes,
                    nowMillis(),
                ),
            )
        }
        startTicker()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        if (!enableTicker) return
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000)
                refreshRemaining()
            }
        }
    }

    private fun buildRequest(): SubmitAttemptRequest {
        val drafts = _state.value.drafts
        val answers = drafts.entries
            .filter { it.value.selectedOptionIds.isNotEmpty() || it.value.answerText.isNotBlank() }
            .map { (questionId, draft) ->
                SubmitAnswerRequest(
                    questionId = questionId,
                    selectedOptionIds = draft.selectedOptionIds.ifEmpty { null },
                    answerText = draft.answerText.ifBlank { null },
                )
            }
        return SubmitAttemptRequest(answers)
    }

    override fun onCleared() {
        tickerJob?.cancel()
        super.onCleared()
    }
}
