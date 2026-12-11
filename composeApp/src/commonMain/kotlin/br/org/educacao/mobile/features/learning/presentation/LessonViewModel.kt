package br.org.educacao.mobile.features.learning.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.data.CourseLesson
import br.org.educacao.mobile.features.learning.data.LearningRepository
import br.org.educacao.mobile.features.learning.data.MAX_NOTE_LENGTH
import br.org.educacao.mobile.features.learning.data.Note
import br.org.educacao.mobile.features.learning.data.Progress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LessonUiState(
    val lesson: CourseLesson? = null,
    val courseTitle: String = "",
    val progress: Progress? = null,
    val notes: List<Note> = emptyList(),
    val isBookmarked: Boolean = false,
    val isLoading: Boolean = false,
    val error: ApiError? = null,
    val loginRequired: Boolean = false,
    val noteDraft: String = "",
    val savingNote: Boolean = false,
)

class LessonViewModel(
    private val catalogRepository: CatalogRepository,
    private val learningRepository: LearningRepository,
    private val courseSlug: String,
    private val lessonId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(LessonUiState(isLoading = true))
    val state: StateFlow<LessonUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val detail = catalogRepository.course(courseSlug)) {
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, error = detail.error)
                }
                is ApiResult.Success -> {
                    val lesson = detail.value.modules
                        .flatMap { it.lessons }
                        .firstOrNull { it.id == lessonId }
                    if (lesson == null) {
                        _state.update {
                            it.copy(isLoading = false, error = ApiError.Http(404))
                        }
                        return@launch
                    }
                    _state.update {
                        it.copy(lesson = lesson, courseTitle = detail.value.title)
                    }
                    refreshLearningState()
                    _state.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    /** Recarrega progresso, notas e favorito; sem matrícula/sessão, marca loginRequired. */
    private suspend fun refreshLearningState() {
        when (val progress = learningRepository.progress(lessonId)) {
            is ApiResult.Success -> _state.update { it.copy(progress = progress.value) }
            is ApiResult.Failure -> if (progress.error == ApiError.Unauthorized) {
                _state.update { it.copy(loginRequired = true) }
            } else {
                _state.update { it.copy(error = progress.error) }
            }
        }
        when (val notes = learningRepository.notes()) {
            is ApiResult.Success -> _state.update {
                it.copy(notes = notes.value.filter { note -> note.lessonId == lessonId })
            }
            is ApiResult.Failure -> if (notes.error == ApiError.Unauthorized) {
                _state.update { it.copy(loginRequired = true) }
            } else {
                _state.update { it.copy(error = notes.error) }
            }
        }
        when (val bookmarks = learningRepository.bookmarks()) {
            is ApiResult.Success -> _state.update { it.copy(isBookmarked = lessonId in bookmarks.value) }
            is ApiResult.Failure -> if (bookmarks.error == ApiError.Unauthorized) {
                _state.update { it.copy(loginRequired = true) }
            } else {
                _state.update { it.copy(error = bookmarks.error) }
            }
        }
    }

    /** Registra a abertura da aula (posição 0). Idempotente no backend. */
    fun markOpened() {
        viewModelScope.launch {
            when (val result = learningRepository.saveProgress(lessonId, 0, null)) {
                is ApiResult.Success -> _state.update { it.copy(progress = result.value) }
                is ApiResult.Failure -> if (result.error == ApiError.Unauthorized) {
                    _state.update { it.copy(loginRequired = true) }
                } else {
                    _state.update { it.copy(error = result.error) }
                }
            }
        }
    }

    fun markCompleted() {
        val position = _state.value.progress?.positionSeconds ?: 0
        viewModelScope.launch {
            when (val result = learningRepository.saveProgress(lessonId, position, true)) {
                is ApiResult.Success -> _state.update { it.copy(progress = result.value) }
                is ApiResult.Failure -> _state.update { it.copy(error = result.error) }
            }
        }
    }

    fun onNoteDraftChange(text: String) {
        _state.update { it.copy(noteDraft = text.take(MAX_NOTE_LENGTH)) }
    }

    fun saveNote() {
        val content = _state.value.noteDraft.trim()
        if (content.isBlank()) return
        viewModelScope.launch {
            _state.update { it.copy(savingNote = true) }
            when (val result = learningRepository.createNote(lessonId, content)) {
                is ApiResult.Success -> {
                    _state.update {
                        it.copy(
                            notes = it.notes + result.value,
                            noteDraft = "",
                            savingNote = false,
                        )
                    }
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(savingNote = false, error = result.error)
                }
            }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            when (learningRepository.deleteNote(noteId)) {
                is ApiResult.Success -> _state.update {
                    it.copy(notes = it.notes.filter { note -> note.id != noteId })
                }
                is ApiResult.Failure -> { /* mantém a nota; erro aparece no refresh */ }
            }
        }
    }

    fun toggleBookmark() {
        val bookmarked = _state.value.isBookmarked
        viewModelScope.launch {
            val result = if (bookmarked) {
                learningRepository.removeBookmark(lessonId)
            } else {
                learningRepository.addBookmark(lessonId)
            }
            when (result) {
                is ApiResult.Success -> _state.update { it.copy(isBookmarked = !bookmarked) }
                is ApiResult.Failure -> _state.update { it.copy(error = result.error) }
            }
        }
    }
}
