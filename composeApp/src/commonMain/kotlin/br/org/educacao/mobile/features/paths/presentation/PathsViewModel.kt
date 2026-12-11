package br.org.educacao.mobile.features.paths.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.paths.data.LearningPath
import br.org.educacao.mobile.features.paths.data.PathCourse
import br.org.educacao.mobile.features.paths.data.PathProgress
import br.org.educacao.mobile.features.paths.data.PathRepository
import br.org.educacao.mobile.features.paths.data.ProjectSubmission
import br.org.educacao.mobile.features.paths.data.SubmitProjectRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PathsUiState(
    val paths: List<LearningPath> = emptyList(),
    val isLoading: Boolean = false,
    val error: ApiError? = null,
    val loginRequired: Boolean = false,
)

class PathsViewModel(
    private val repository: PathRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(PathsUiState(isLoading = true))
    val state: StateFlow<PathsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val result = repository.paths()) {
                is ApiResult.Success -> _state.update {
                    it.copy(paths = result.value, isLoading = false)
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
}

data class PathDetailUiState(
    val path: LearningPath? = null,
    val courses: List<PathCourse> = emptyList(),
    val progress: PathProgress? = null,
    val submission: ProjectSubmission? = null,
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val error: ApiError? = null,
    val submitError: ApiError? = null,
    val loginRequired: Boolean = false,
)

class PathDetailViewModel(
    private val repository: PathRepository,
    private val pathId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(PathDetailUiState(isLoading = true))
    val state: StateFlow<PathDetailUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            val pathResult = repository.path(pathId)
            if (pathResult is ApiResult.Failure) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = pathResult.error,
                        loginRequired = pathResult.error == ApiError.Unauthorized,
                    )
                }
                return@launch
            }
            val coursesResult = repository.pathCourses(pathId)
            val progressResult = repository.pathProgress(pathId)
            _state.update {
                it.copy(
                    path = (pathResult as ApiResult.Success).value,
                    courses = (coursesResult as? ApiResult.Success)?.value ?: emptyList(),
                    progress = (progressResult as? ApiResult.Success)?.value,
                    isLoading = false,
                    error = (coursesResult as? ApiResult.Failure)?.error
                        ?: (progressResult as? ApiResult.Failure)?.error,
                )
            }
        }
    }

    /** Entrega de projeto; sem curso concluído na trilha o servidor devolve 409. */
    fun submitProject(title: String, description: String?, portfolioUrl: String) {
        viewModelScope.launch {
            _state.update { it.copy(isSubmitting = true, submitError = null) }
            when (val result = repository.submitProject(
                pathId,
                SubmitProjectRequest(title, description, portfolioUrl),
            )) {
                is ApiResult.Success -> _state.update {
                    it.copy(submission = result.value, isSubmitting = false)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isSubmitting = false, submitError = result.error)
                }
            }
        }
    }
}
