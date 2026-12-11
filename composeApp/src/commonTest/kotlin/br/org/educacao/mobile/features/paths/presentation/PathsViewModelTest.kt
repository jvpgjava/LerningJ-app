package br.org.educacao.mobile.features.paths.presentation

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.features.paths.data.LearningPath
import br.org.educacao.mobile.features.paths.data.PathCourse
import br.org.educacao.mobile.features.paths.data.PathProgress
import br.org.educacao.mobile.features.paths.data.PathProgressCourse
import br.org.educacao.mobile.features.paths.data.PathRepository
import br.org.educacao.mobile.features.paths.data.ProjectSubmission
import br.org.educacao.mobile.features.paths.data.SubmitProjectRequest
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
class PathsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeRepository(
        var pathsResult: ApiResult<List<LearningPath>> = ApiResult.Success(emptyList()),
        var pathResult: ApiResult<LearningPath> = ApiResult.Success(
            LearningPath("p1", "Trilha Kotlin", null, "o1", "PUBLISHED", "2026-12-11T09:00:00Z"),
        ),
        var coursesResult: ApiResult<List<PathCourse>> = ApiResult.Success(
            listOf(PathCourse("c1", 0, null), PathCourse("c2", 1, "c1")),
        ),
        var progressResult: ApiResult<PathProgress> = ApiResult.Success(
            PathProgress(
                "p1", "Trilha Kotlin", 50.0,
                listOf(
                    PathProgressCourse("c1", "Kotlin Básico", true, true, 100.0),
                    PathProgressCourse("c2", "Kotlin Avançado", false, false, 0.0),
                ),
            ),
        ),
        var submitResult: ApiResult<ProjectSubmission> = ApiResult.Success(
            ProjectSubmission(
                "s1", "p1", "u1", "Projeto", null, "https://exemplo.org/p",
                "SUBMITTED", null, "2026-12-11T11:00:00Z", null,
            ),
        ),
    ) : PathRepository {
        var lastProject: SubmitProjectRequest? = null

        override suspend fun paths(): ApiResult<List<LearningPath>> = pathsResult
        override suspend fun path(pathId: String): ApiResult<LearningPath> = pathResult
        override suspend fun pathCourses(pathId: String): ApiResult<List<PathCourse>> = coursesResult
        override suspend fun pathProgress(pathId: String): ApiResult<PathProgress> = progressResult
        override suspend fun submitProject(
            pathId: String,
            request: SubmitProjectRequest,
        ): ApiResult<ProjectSubmission> {
            lastProject = request
            return submitResult
        }
    }

    @Test
    fun listLoadsPublishedPaths() = runTest(testDispatcher) {
        val repo = FakeRepository(
            pathsResult = ApiResult.Success(
                listOf(
                    LearningPath("p1", "Trilha Kotlin", null, "o1", "PUBLISHED", "2026-12-11T09:00:00Z"),
                ),
            ),
        )
        val viewModel = PathsViewModel(repo)
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.paths.size)
        assertEquals("Trilha Kotlin", viewModel.state.value.paths.first().title)
        assertNull(viewModel.state.value.error)
    }

    @Test
    fun detailLoadsPathCoursesAndProgress() = runTest(testDispatcher) {
        val viewModel = PathDetailViewModel(FakeRepository(), "p1")
        advanceUntilIdle()
        val state = viewModel.state.value
        assertEquals("Trilha Kotlin", state.path?.title)
        assertEquals(2, state.courses.size)
        assertEquals("c1", state.courses.last().prerequisiteCourseId)
        assertEquals(50.0, state.progress?.overallPercent)
        assertTrue(state.progress?.courses?.first()?.completed == true)
    }

    @Test
    fun detailWithoutAuthSetsLoginRequired() = runTest(testDispatcher) {
        val repo = FakeRepository(pathResult = ApiResult.Failure(ApiError.Unauthorized))
        val viewModel = PathDetailViewModel(repo, "p1")
        advanceUntilIdle()
        assertTrue(viewModel.state.value.loginRequired)
        assertNull(viewModel.state.value.path)
    }

    @Test
    fun submitProjectSuccessStoresSubmission() = runTest(testDispatcher) {
        val viewModel = PathDetailViewModel(FakeRepository(), "p1")
        advanceUntilIdle()
        viewModel.submitProject("Projeto", null, "https://exemplo.org/p")
        advanceUntilIdle()
        assertEquals("SUBMITTED", viewModel.state.value.submission?.status)
        assertNull(viewModel.state.value.submitError)
    }

    @Test
    fun submitProjectConflictSurfacesSubmitError() = runTest(testDispatcher) {
        val repo = FakeRepository(submitResult = ApiResult.Failure(ApiError.Http(409)))
        val viewModel = PathDetailViewModel(repo, "p1")
        advanceUntilIdle()
        viewModel.submitProject("Projeto", null, "https://exemplo.org/p")
        advanceUntilIdle()
        assertEquals(ApiError.Http(409), viewModel.state.value.submitError)
        assertNull(viewModel.state.value.submission)
    }
}
