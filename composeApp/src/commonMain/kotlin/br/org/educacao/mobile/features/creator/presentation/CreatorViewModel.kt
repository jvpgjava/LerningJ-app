package br.org.educacao.mobile.features.creator.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.creator.data.CourseMetrics
import br.org.educacao.mobile.features.creator.data.CreatorRepository
import br.org.educacao.mobile.features.creator.data.Dashboard
import br.org.educacao.mobile.features.creator.data.Download
import br.org.educacao.mobile.features.creator.data.IndexStatus
import br.org.educacao.mobile.features.creator.data.Material
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CreatorDashboardUiState(
    val dashboard: Dashboard? = null,
    val isLoading: Boolean = false,
    val error: ApiError? = null,
    val loginRequired: Boolean = false,
)

class CreatorDashboardViewModel(
    private val repository: CreatorRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(CreatorDashboardUiState(isLoading = true))
    val state: StateFlow<CreatorDashboardUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, loginRequired = false) }
            when (val result = repository.dashboard()) {
                is ApiResult.Success -> _state.update {
                    it.copy(dashboard = result.value, isLoading = false)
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

data class CreatorCourseUiState(
    val metrics: CourseMetrics? = null,
    val materials: List<Material> = emptyList(),
    val indexStatus: List<IndexStatus> = emptyList(),
    val isLoading: Boolean = false,
    val error: ApiError? = null,
    val download: Download? = null,
    val downloadingMaterialId: String? = null,
)

class CreatorCourseViewModel(
    private val repository: CreatorRepository,
    private val courseId: String,
) : ViewModel() {

    private val _state = MutableStateFlow(CreatorCourseUiState(isLoading = true))
    val state: StateFlow<CreatorCourseUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null, download = null) }
            val metrics = repository.metrics(courseId)
            val materials = repository.materials(courseId)
            val index = repository.indexStatus(courseId)
            _state.update { current ->
                var next = current.copy(isLoading = false)
                if (metrics is ApiResult.Success) next = next.copy(metrics = metrics.value)
                if (materials is ApiResult.Success) next = next.copy(materials = materials.value)
                if (index is ApiResult.Success) next = next.copy(indexStatus = index.value)
                val firstError = listOf(metrics, materials, index)
                    .filterIsInstance<ApiResult.Failure>()
                    .firstOrNull()
                if (firstError != null) next = next.copy(error = firstError.error)
                next
            }
        }
    }

    /** Pede a URL assinada (15 min) do material; a abertura fica com a tela. */
    fun requestDownload(materialId: String) {
        viewModelScope.launch {
            _state.update { it.copy(downloadingMaterialId = materialId, download = null) }
            when (val result = repository.downloadUrl(materialId)) {
                is ApiResult.Success -> _state.update {
                    it.copy(download = result.value, downloadingMaterialId = null)
                }
                is ApiResult.Failure -> _state.update {
                    it.copy(error = result.error, downloadingMaterialId = null)
                }
            }
        }
    }

    /** Marca a URL assinada como consumida para permitir novo download do mesmo material. */
    fun consumeDownload() {
        _state.update { it.copy(download = null) }
    }
}
