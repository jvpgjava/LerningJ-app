package br.org.educacao.mobile.features.learning.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.learning.data.Enrollment
import br.org.educacao.mobile.features.learning.data.EnrollmentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MyCoursesUiState(
    val enrollments: List<Enrollment> = emptyList(),
    val isLoading: Boolean = false,
    val error: ApiError? = null,
    val loginRequired: Boolean = false,
)

class MyCoursesViewModel(
    private val repository: EnrollmentRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MyCoursesUiState(isLoading = true))
    val state: StateFlow<MyCoursesUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val result = repository.myEnrollments()) {
                is ApiResult.Success -> _state.update {
                    it.copy(enrollments = result.value, isLoading = false)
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

    fun cancel(courseId: String) {
        viewModelScope.launch {
            when (repository.cancel(courseId)) {
                is ApiResult.Success -> refresh()
                is ApiResult.Failure -> { /* mantém a lista; erro aparece no refresh */ }
            }
        }
    }
}
