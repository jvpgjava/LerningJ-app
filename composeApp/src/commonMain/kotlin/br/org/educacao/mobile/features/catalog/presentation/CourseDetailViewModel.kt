package br.org.educacao.mobile.features.catalog.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.data.CourseDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CourseDetailUiState(
    val detail: CourseDetail? = null,
    val isLoading: Boolean = false,
    val error: ApiError? = null,
)

class CourseDetailViewModel(
    private val repository: CatalogRepository,
    private val slug: String,
) : ViewModel() {

    private val _state = MutableStateFlow(CourseDetailUiState(isLoading = true))
    val state: StateFlow<CourseDetailUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            when (val result = repository.course(slug)) {
                is ApiResult.Success -> _state.update {
                    it.copy(detail = result.value, isLoading = false)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(isLoading = false, error = result.error)
                }
            }
        }
    }
}
