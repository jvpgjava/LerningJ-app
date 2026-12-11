package br.org.educacao.mobile.features.catalog.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.data.Category
import br.org.educacao.mobile.features.catalog.data.CourseLevel
import br.org.educacao.mobile.features.catalog.data.CourseSort
import br.org.educacao.mobile.features.catalog.data.CourseSummary
import br.org.educacao.mobile.features.catalog.data.Tag
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CatalogUiState(
    val query: String = "",
    val categories: List<Category> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val selectedCategory: String? = null,
    val selectedTag: String? = null,
    val selectedLevel: CourseLevel? = null,
    val sort: CourseSort = CourseSort.CREATED_AT,
    val courses: List<CourseSummary> = emptyList(),
    val total: Long = 0,
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val error: ApiError? = null,
) {
    val hasMore: Boolean get() = courses.size < total
}

private const val PAGE_SIZE = 20

class CatalogViewModel(private val repository: CatalogRepository) : ViewModel() {

    private val _state = MutableStateFlow(CatalogUiState(isLoading = true))
    val state: StateFlow<CatalogUiState> = _state.asStateFlow()

    private var page = 0

    init {
        refresh()
    }

    fun refresh() {
        page = 0
        viewModelScope.launch {
            _state.update { it.copy(isLoading = true, error = null) }
            val categoriesDeferred = async { repository.categories() }
            val tagsDeferred = async { repository.tags() }
            val coursesResult = loadPage(0)
            val categories = categoriesDeferred.await()
            val tags = tagsDeferred.await()
            _state.update { current ->
                var next = current
                if (categories is ApiResult.Success) next = next.copy(categories = categories.value)
                if (tags is ApiResult.Success) next = next.copy(tags = tags.value)
                when (coursesResult) {
                    is ApiResult.Success -> next.copy(
                        courses = coursesResult.value.items,
                        total = coursesResult.value.total,
                        isLoading = false,
                        error = null,
                    )
                    is ApiResult.Failure -> next.copy(isLoading = false, error = coursesResult.error)
                }
            }
        }
    }

    fun loadMore() {
        val current = _state.value
        if (current.isLoading || current.isLoadingMore || !current.hasMore) return
        viewModelScope.launch {
            _state.update { it.copy(isLoadingMore = true) }
            val nextPage = page + 1
            when (val result = loadPage(nextPage)) {
                is ApiResult.Success -> {
                    page = nextPage
                    _state.update {
                        it.copy(
                            courses = it.courses + result.value.items,
                            total = result.value.total,
                            isLoadingMore = false,
                        )
                    }
                }
                is ApiResult.Failure -> _state.update { it.copy(isLoadingMore = false, error = result.error) }
            }
        }
    }

    fun onQueryChange(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun search() = refresh()

    fun selectCategory(slug: String?) {
        _state.update { it.copy(selectedCategory = slug) }
        refresh()
    }

    fun selectTag(slug: String?) {
        _state.update { it.copy(selectedTag = slug) }
        refresh()
    }

    fun selectLevel(level: CourseLevel?) {
        _state.update { it.copy(selectedLevel = level) }
        refresh()
    }

    fun selectSort(sort: CourseSort) {
        _state.update { it.copy(sort = sort) }
        refresh()
    }

    private suspend fun loadPage(page: Int) =
        repository.courses(
            query = _state.value.query.ifBlank { null },
            category = _state.value.selectedCategory,
            tag = _state.value.selectedTag,
            level = _state.value.selectedLevel,
            sort = _state.value.sort,
            page = page,
            size = PAGE_SIZE,
        )
}
