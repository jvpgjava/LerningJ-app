package br.org.educacao.mobile.features.tutor.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.tutor.data.TutorAction
import br.org.educacao.mobile.features.tutor.data.TutorConversation
import br.org.educacao.mobile.features.tutor.data.TutorMessage
import br.org.educacao.mobile.features.tutor.data.TutorRepository
import br.org.educacao.mobile.features.tutor.data.TutorStreamEvent
import br.org.educacao.mobile.features.tutor.data.TutorUsage
import br.org.educacao.mobile.features.tutor.data.tutorProviderLabel
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TutorConversationsUiState(
    val conversations: List<TutorConversation> = emptyList(),
    val usage: TutorUsage? = null,
    val isLoading: Boolean = false,
    val error: ApiError? = null,
    val loginRequired: Boolean = false,
)

class TutorConversationsViewModel(
    private val repository: TutorRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(TutorConversationsUiState(isLoading = true))
    val state: StateFlow<TutorConversationsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val result = repository.listConversations()) {
                is ApiResult.Success -> _state.update {
                    it.copy(conversations = result.value, isLoading = false)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(
                        isLoading = false,
                        error = result.error,
                        loginRequired = result.error == ApiError.Unauthorized,
                    )
                }
            }
            refreshUsage()
        }
    }

    fun delete(conversationId: String) {
        viewModelScope.launch {
            when (val result = repository.deleteConversation(conversationId)) {
                is ApiResult.Success -> _state.update { state ->
                    state.copy(
                        conversations = state.conversations.filter { it.id != conversationId },
                    )
                }
                is ApiResult.Failure -> _state.update { it.copy(error = result.error) }
            }
        }
    }

    private suspend fun refreshUsage() {
        val result = repository.usage()
        if (result is ApiResult.Success) {
            _state.update { it.copy(usage = result.value) }
        }
    }
}

data class TutorChatUiState(
    val conversationId: String? = null,
    val messages: List<TutorMessage> = emptyList(),
    val draft: String = "",
    val action: TutorAction = TutorAction.ASK,
    val usage: TutorUsage? = null,
    val isLoading: Boolean = false,
    val isStreaming: Boolean = false,
    val isLoadingMore: Boolean = false,
    val nextCursor: String? = null,
    val error: ApiError? = null,
    val loginRequired: Boolean = false,
    val providerLabel: String? = null,
    val fallback: Boolean = false,
    val sourceCount: Int? = null,
    val replayed: Boolean = false,
    val cancelled: Boolean = false,
    val canRetry: Boolean = false,
)

class TutorChatViewModel(
    private val repository: TutorRepository,
    conversationId: String? = null,
    private val courseId: String? = null,
    private val lessonId: String? = null,
    private val conversationTitle: String? = null,
    private val idempotencyKeyFactory: () -> String = { newIdempotencyKey() },
) : ViewModel() {

    private val _state = MutableStateFlow(
        TutorChatUiState(conversationId = conversationId, isLoading = conversationId != null),
    )
    val state: StateFlow<TutorChatUiState> = _state.asStateFlow()

    private var streamJob: Job? = null
    private var pending: PendingSend? = null

    private data class PendingSend(val content: String, val action: TutorAction, val key: String)

    init {
        if (conversationId != null) loadHistory()
        viewModelScope.launch { refreshUsage() }
    }

    fun loadHistory() {
        val id = _state.value.conversationId ?: return
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val result = repository.history(id)) {
                is ApiResult.Success -> _state.update {
                    it.copy(
                        messages = result.value.messages,
                        nextCursor = result.value.nextCursor,
                        isLoading = false,
                    )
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

    /** Cursor do backend busca mensagens mais antigas: entram no início. */
    fun loadMore() {
        val current = _state.value
        val id = current.conversationId ?: return
        val cursor = current.nextCursor ?: return
        if (current.isLoadingMore) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingMore = true) }
            when (val result = repository.history(id, cursor = cursor)) {
                is ApiResult.Success -> _state.update { state ->
                    val known = state.messages.map { it.id }.toSet()
                    state.copy(
                        messages = result.value.messages.filter { it.id !in known } +
                            state.messages,
                        nextCursor = result.value.nextCursor,
                        isLoadingMore = false,
                    )
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoadingMore = false, error = result.error)
                }
            }
        }
    }

    fun onDraftChange(value: String) {
        if (pending != null && value != pending?.content) pending = null
        _state.update { it.copy(draft = value, canRetry = pending != null) }
    }

    fun onActionChange(action: TutorAction) {
        _state.update { it.copy(action = action) }
    }

    fun send() {
        val current = _state.value
        if (current.isStreaming || current.draft.isBlank()) return
        val attempt = pending?.takeIf {
            it.content == current.draft.trim() && it.action == current.action
        } ?: PendingSend(current.draft.trim(), current.action, idempotencyKeyFactory())
        pending = attempt
        streamJob = viewModelScope.launch { stream(attempt) }
    }

    /** Reenvia com a mesma chave: se o backend concluiu, ele reproduz sem cobrar quota. */
    fun retry() {
        val attempt = pending ?: return
        if (_state.value.isStreaming) return
        streamJob = viewModelScope.launch { stream(attempt) }
    }

    /** Desconecta o SSE; o backend marca a resposta parcial como INCOMPLETE. */
    fun stop() {
        streamJob?.cancel()
    }

    private suspend fun stream(attempt: PendingSend) {
        val conversationId = ensureConversation() ?: return
        val userLocalId = "local-user-${attempt.key}"
        val assistantLocalId = "local-assistant-${attempt.key}"
        _state.update { state ->
            state.copy(
                messages = state.messages.filter {
                    it.id != userLocalId && it.id != assistantLocalId
                } + listOf(
                    TutorMessage(
                        id = userLocalId, role = "USER", content = attempt.content,
                        status = "COMPLETED", createdAt = "",
                    ),
                    TutorMessage(
                        id = assistantLocalId, role = "ASSISTANT", content = "",
                        status = "STREAMING", createdAt = "",
                    ),
                ),
                isStreaming = true,
                error = null,
                loginRequired = false,
                cancelled = false,
                canRetry = false,
                sourceCount = null,
                replayed = false,
            )
        }
        var receivedMetadata = false
        var streamFailed = false
        try {
            val result = repository.sendMessage(
                conversationId = conversationId,
                content = attempt.content,
                action = attempt.action,
                idempotencyKey = attempt.key,
            ) { event ->
                when (event) {
                    is TutorStreamEvent.Metadata -> {
                        receivedMetadata = true
                        _state.update {
                            it.copy(
                                fallback = event.fallback,
                                sourceCount = event.sourceCount,
                                replayed = event.replayed,
                                providerLabel = tutorProviderLabel(
                                    event.provider, event.model, event.fallback,
                                ),
                            )
                        }
                    }
                    is TutorStreamEvent.Delta -> updateAssistant(assistantLocalId) {
                        it.copy(content = it.content + event.text)
                    }
                    is TutorStreamEvent.Citation -> updateAssistant(assistantLocalId) { message ->
                        if (message.citations.any { it.citationId == event.citation.citationId }) {
                            message
                        } else {
                            message.copy(citations = message.citations + event.citation)
                        }
                    }
                    is TutorStreamEvent.Done -> {
                        pending = null
                        _state.update { state ->
                            state.copy(
                                messages = state.messages.map { message ->
                                    if (message.id == assistantLocalId) {
                                        message.copy(
                                            id = event.assistantMessageId,
                                            status = event.status,
                                        )
                                    } else {
                                        message
                                    }
                                },
                                draft = "",
                                canRetry = false,
                            )
                        }
                    }
                    is TutorStreamEvent.Error -> {
                        streamFailed = true
                        _state.update {
                            it.copy(error = streamError(event.code), canRetry = true)
                        }
                        updateAssistant(assistantLocalId) { it.copy(status = "FAILED") }
                    }
                }
            }
            when (result) {
                is ApiResult.Success -> {
                    if (!streamFailed) refreshUsage()
                    _state.update { it.copy(isStreaming = false) }
                }
                is ApiResult.Failure -> {
                    _state.update { state ->
                        state.copy(
                            isStreaming = false,
                            error = result.error,
                            loginRequired = result.error == ApiError.Unauthorized,
                            canRetry = true,
                            messages = if (receivedMetadata) {
                                state.messages.map { message ->
                                    if (message.id == assistantLocalId &&
                                        message.status == "STREAMING"
                                    ) {
                                        message.copy(status = "INCOMPLETE")
                                    } else {
                                        message
                                    }
                                }
                            } else {
                                state.messages.filter {
                                    it.id != userLocalId && it.id != assistantLocalId
                                }
                            },
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            pending = null
            _state.update { state ->
                state.copy(
                    isStreaming = false,
                    cancelled = true,
                    canRetry = false,
                    messages = state.messages.map { message ->
                        if (message.id == assistantLocalId && message.status == "STREAMING") {
                            message.copy(status = "INCOMPLETE")
                        } else {
                            message
                        }
                    },
                )
            }
            throw e
        } finally {
            streamJob = null
        }
    }

    private suspend fun ensureConversation(): String? {
        _state.value.conversationId?.let { return it }
        val course = courseId
        if (course == null) {
            _state.update {
                it.copy(error = ApiError.Validation("Abra o tutor a partir de um curso."))
            }
            return null
        }
        _state.update { it.copy(isStreaming = true, error = null) }
        return when (val result = repository.createConversation(course, lessonId, conversationTitle)) {
            is ApiResult.Success -> {
                _state.update { it.copy(conversationId = result.value.id) }
                result.value.id
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        isStreaming = false,
                        error = result.error,
                        loginRequired = result.error == ApiError.Unauthorized,
                        canRetry = true,
                    )
                }
                null
            }
        }
    }

    private fun updateAssistant(id: String, transform: (TutorMessage) -> TutorMessage) {
        _state.update { state ->
            state.copy(
                messages = state.messages.map { if (it.id == id) transform(it) else it },
            )
        }
    }

    private suspend fun refreshUsage() {
        when (val result = repository.usage()) {
            is ApiResult.Success -> _state.update { it.copy(usage = result.value) }
            is ApiResult.Failure -> if (result.error == ApiError.Unauthorized) {
                _state.update { it.copy(loginRequired = true) }
            }
        }
    }

    private fun streamError(code: String): ApiError.Problem {
        val status = when (code) {
            "quota_exceeded" -> 429
            "queue_full", "unavailable" -> 503
            "forbidden" -> 403
            "not_found" -> 404
            "bad_request", "validation_failed" -> 400
            else -> 500
        }
        return ApiError.Problem(status, code)
    }
}

internal fun newIdempotencyKey(): String {
    val a = Random.nextLong().toULong().toString(16)
    val b = Random.nextLong().toULong().toString(16)
    return "m05-$a-$b"
}
