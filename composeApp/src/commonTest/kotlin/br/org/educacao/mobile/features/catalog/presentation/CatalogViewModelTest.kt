package br.org.educacao.mobile.features.catalog.presentation

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.data.Category
import br.org.educacao.mobile.features.catalog.data.CourseDetail
import br.org.educacao.mobile.features.catalog.data.CourseLevel
import br.org.educacao.mobile.features.catalog.data.CourseSort
import br.org.educacao.mobile.features.catalog.data.CourseSummary
import br.org.educacao.mobile.features.catalog.data.PageResponse
import br.org.educacao.mobile.features.catalog.data.Tag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun summary(id: String) = CourseSummary(
        id = id,
        slug = "curso-$id",
        title = "Curso $id",
        ownerId = "owner",
        status = "PUBLISHED",
        version = 1,
    )

    private class FakeRepository(
        var coursesResult: ApiResult<PageResponse<CourseSummary>> = ApiResult.Success(
            PageResponse(listOf(), 0, 0, 20),
        ),
    ) : CatalogRepository {
        var lastLevel: CourseLevel? = null
        var lastQuery: String? = null
        var calls = 0

        override suspend fun courses(
            query: String?,
            category: String?,
            tag: String?,
            level: CourseLevel?,
            sort: CourseSort,
            page: Int,
            size: Int,
        ): ApiResult<PageResponse<CourseSummary>> {
            calls++
            lastLevel = level
            lastQuery = query
            return coursesResult
        }

        override suspend fun course(slug: String): ApiResult<CourseDetail> =
            ApiResult.Failure(ApiError.Http(404))

        override suspend fun categories(): ApiResult<List<Category>> =
            ApiResult.Success(listOf(Category("c1", "programacao", "Programação")))

        override suspend fun tags(): ApiResult<List<Tag>> =
            ApiResult.Success(listOf(Tag("t1", "kotlin", "Kotlin")))
    }

    @Test
    fun initialLoadPopulatesCoursesCategoriesAndTags() = runTest(testDispatcher) {
        val repo = FakeRepository(
            ApiResult.Success(PageResponse(listOf(summary("1"), summary("2")), 2, 0, 20)),
        )
        val viewModel = CatalogViewModel(repo)
        advanceUntilIdle()
        val state = viewModel.state.value
        assertEquals(2, state.courses.size)
        assertEquals(2L, state.total)
        assertEquals("Programação", state.categories.first().name)
        assertEquals("Kotlin", state.tags.first().name)
        assertNull(state.error)
    }

    @Test
    fun loadFailureSurfacesError() = runTest(testDispatcher) {
        val repo = FakeRepository(ApiResult.Failure(ApiError.Network))
        val viewModel = CatalogViewModel(repo)
        advanceUntilIdle()
        assertEquals(ApiError.Network, viewModel.state.value.error)
        assertTrue(viewModel.state.value.courses.isEmpty())
    }

    @Test
    fun selectLevelReloadsWithLevelFilter() = runTest(testDispatcher) {
        val repo = FakeRepository()
        val viewModel = CatalogViewModel(repo)
        advanceUntilIdle()
        val callsBefore = repo.calls
        viewModel.selectLevel(CourseLevel.BEGINNER)
        advanceUntilIdle()
        assertTrue(repo.calls > callsBefore)
        assertEquals(CourseLevel.BEGINNER, repo.lastLevel)
    }
}
