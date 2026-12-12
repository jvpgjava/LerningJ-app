package br.org.educacao.mobile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import br.org.educacao.mobile.core.config.AppConfig
import br.org.educacao.mobile.core.designsystem.LearningJTheme
import br.org.educacao.mobile.core.network.createHttpClient
import br.org.educacao.mobile.core.session.AccessTokenProvider
import br.org.educacao.mobile.core.session.NoAccessTokenProvider
import br.org.educacao.mobile.features.assessment.data.AssessmentRepository
import br.org.educacao.mobile.features.assessment.data.KtorAssessmentRepository
import br.org.educacao.mobile.features.assessment.presentation.QuizScreen
import br.org.educacao.mobile.features.catalog.data.CatalogRepository
import br.org.educacao.mobile.features.catalog.data.KtorCatalogRepository
import br.org.educacao.mobile.features.catalog.presentation.CatalogScreen
import br.org.educacao.mobile.features.catalog.presentation.CourseDetailScreen
import br.org.educacao.mobile.features.certificates.data.CertificateRepository
import br.org.educacao.mobile.features.certificates.data.KtorCertificateRepository
import br.org.educacao.mobile.features.certificates.presentation.CertificatesScreen
import br.org.educacao.mobile.features.certificates.presentation.VerifyCertificateScreen
import br.org.educacao.mobile.features.creator.data.CreatorRepository
import br.org.educacao.mobile.features.creator.data.KtorCreatorRepository
import br.org.educacao.mobile.features.creator.presentation.CreatorCourseScreen
import br.org.educacao.mobile.features.creator.presentation.CreatorDashboardScreen
import br.org.educacao.mobile.features.home.HomeScreen
import br.org.educacao.mobile.features.learning.data.EnrollmentRepository
import br.org.educacao.mobile.features.learning.data.KtorEnrollmentRepository
import br.org.educacao.mobile.features.learning.data.KtorLearningRepository
import br.org.educacao.mobile.features.learning.data.LearningRepository
import br.org.educacao.mobile.features.learning.presentation.LessonScreen
import br.org.educacao.mobile.features.learning.presentation.MyCoursesScreen
import br.org.educacao.mobile.features.paths.data.KtorPathRepository
import br.org.educacao.mobile.features.paths.data.PathRepository
import br.org.educacao.mobile.features.paths.presentation.PathDetailScreen
import br.org.educacao.mobile.features.paths.presentation.PathsScreen
import br.org.educacao.mobile.features.tutor.data.KtorTutorRepository
import br.org.educacao.mobile.features.tutor.data.TutorRepository
import br.org.educacao.mobile.features.tutor.presentation.TutorChatScreen
import br.org.educacao.mobile.features.tutor.presentation.TutorConversationsScreen
import kotlinx.serialization.Serializable

@Serializable
object Home

@Serializable
object Catalog

@Serializable
data class CourseDetailRoute(val slug: String)

@Serializable
object MyCourses

@Serializable
data class LessonRoute(val courseId: String, val courseSlug: String, val lessonId: String)

@Serializable
object CreatorDashboard

@Serializable
data class CreatorCourseRoute(val courseId: String)

@Serializable
object Paths

@Serializable
data class PathDetailRoute(val pathId: String)

@Serializable
data class QuizRoute(val quizId: String, val attemptId: String? = null)

@Serializable
object Certificates

@Serializable
object VerifyCertificate

@Serializable
object TutorConversations

@Serializable
data class TutorChatRoute(
    val conversationId: String? = null,
    val courseId: String? = null,
    val lessonId: String? = null,
    val title: String? = null,
)

/**
 * Raiz de dependências simples por construtor. O [tokenProvider] é a porta de
 * sessão mínima do M03: sem M02, [NoAccessTokenProvider] devolve null e as
 * chamadas autenticadas falham com Unauthorized antes de tocar na rede.
 */
class AppDependencies(
    config: AppConfig = AppConfig.default(),
    tokenProvider: AccessTokenProvider = NoAccessTokenProvider,
) {
    private val httpClient = createHttpClient(config, tokenProvider = tokenProvider)
    val catalogRepository: CatalogRepository = KtorCatalogRepository(httpClient)
    val enrollmentRepository: EnrollmentRepository =
        KtorEnrollmentRepository(httpClient, tokenProvider)
    val learningRepository: LearningRepository =
        KtorLearningRepository(httpClient, tokenProvider)
    val creatorRepository: CreatorRepository =
        KtorCreatorRepository(httpClient, tokenProvider)
    val assessmentRepository: AssessmentRepository =
        KtorAssessmentRepository(httpClient, tokenProvider)
    val pathRepository: PathRepository =
        KtorPathRepository(httpClient, tokenProvider)
    val certificateRepository: CertificateRepository =
        KtorCertificateRepository(httpClient, tokenProvider)
    val tutorRepository: TutorRepository =
        KtorTutorRepository(httpClient, tokenProvider)
}

@Composable
fun App() {
    val dependencies = remember { AppDependencies() }
    LearningJTheme {
        val navController = rememberNavController()
        NavHost(navController = navController, startDestination = Home) {
            composable<Home> {
                HomeScreen(
                    onExploreCatalog = { navController.navigate(Catalog) },
                    onMyCourses = { navController.navigate(MyCourses) },
                    onCreatorStudio = { navController.navigate(CreatorDashboard) },
                    onPaths = { navController.navigate(Paths) },
                    onCertificates = { navController.navigate(Certificates) },
                    onVerifyCertificate = { navController.navigate(VerifyCertificate) },
                    onTutor = { navController.navigate(TutorConversations) },
                )
            }
            composable<Catalog> {
                CatalogScreen(
                    repository = dependencies.catalogRepository,
                    onCourseClick = { slug -> navController.navigate(CourseDetailRoute(slug)) },
                )
            }
            composable<CourseDetailRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<CourseDetailRoute>()
                CourseDetailScreen(
                    repository = dependencies.catalogRepository,
                    slug = route.slug,
                    onOpenTutor = { courseId, title ->
                        navController.navigate(
                            TutorChatRoute(courseId = courseId, title = title),
                        )
                    },
                )
            }
            composable<MyCourses> {
                MyCoursesScreen(
                    repository = dependencies.enrollmentRepository,
                    onResume = { courseId, courseSlug, lessonId ->
                        navController.navigate(LessonRoute(courseId, courseSlug, lessonId))
                    },
                    onExploreCatalog = { navController.navigate(Catalog) },
                )
            }
            composable<LessonRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<LessonRoute>()
                LessonScreen(
                    catalogRepository = dependencies.catalogRepository,
                    learningRepository = dependencies.learningRepository,
                    courseSlug = route.courseSlug,
                    lessonId = route.lessonId,
                    onOpenTutor = {
                        navController.navigate(
                            TutorChatRoute(
                                courseId = route.courseId,
                                lessonId = route.lessonId,
                                title = "Tutor da aula",
                            ),
                        )
                    },
                )
            }
            composable<CreatorDashboard> {
                CreatorDashboardScreen(
                    repository = dependencies.creatorRepository,
                    onCourseClick = { courseId ->
                        navController.navigate(CreatorCourseRoute(courseId))
                    },
                )
            }
            composable<CreatorCourseRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<CreatorCourseRoute>()
                CreatorCourseScreen(
                    repository = dependencies.creatorRepository,
                    courseId = route.courseId,
                )
            }
            composable<Paths> {
                PathsScreen(
                    repository = dependencies.pathRepository,
                    onPathClick = { pathId -> navController.navigate(PathDetailRoute(pathId)) },
                )
            }
            composable<PathDetailRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<PathDetailRoute>()
                PathDetailScreen(
                    repository = dependencies.pathRepository,
                    pathId = route.pathId,
                )
            }
            composable<QuizRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<QuizRoute>()
                QuizScreen(
                    repository = dependencies.assessmentRepository,
                    quizId = route.quizId,
                    attemptId = route.attemptId,
                )
            }
            composable<Certificates> {
                CertificatesScreen(
                    repository = dependencies.certificateRepository,
                )
            }
            composable<VerifyCertificate> {
                VerifyCertificateScreen(
                    repository = dependencies.certificateRepository,
                )
            }
            composable<TutorConversations> {
                TutorConversationsScreen(
                    repository = dependencies.tutorRepository,
                    onConversationClick = { conversationId ->
                        navController.navigate(
                            TutorChatRoute(conversationId = conversationId),
                        )
                    },
                )
            }
            composable<TutorChatRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<TutorChatRoute>()
                TutorChatScreen(
                    repository = dependencies.tutorRepository,
                    conversationId = route.conversationId,
                    courseId = route.courseId,
                    lessonId = route.lessonId,
                    title = route.title,
                )
            }
        }
    }
}
