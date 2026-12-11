package br.org.educacao.mobile.features.paths.data

import kotlinx.serialization.Serializable

/**
 * DTOs de trilhas e projetos (E07), campo a campo com o education-service
 * (PathResponses) e o openapi.yaml. A lista de trilhas publicadas é
 * pública; detalhe, cursos, progresso e entrega de projeto exigem
 * autenticação.
 */
@Serializable
data class LearningPath(
    val id: String,
    val title: String,
    val description: String? = null,
    val ownerId: String,
    val status: String,
    val createdAt: String,
)

@Serializable
data class PathCourse(
    val courseId: String,
    val position: Int = 0,
    val prerequisiteCourseId: String? = null,
)

@Serializable
data class PathProgressCourse(
    val courseId: String,
    val courseTitle: String? = null,
    val enrolled: Boolean = false,
    val completed: Boolean = false,
    val progressPercent: Double = 0.0,
)

@Serializable
data class PathProgress(
    val pathId: String,
    val title: String,
    val overallPercent: Double = 0.0,
    val courses: List<PathProgressCourse> = emptyList(),
)

@Serializable
data class SubmitProjectRequest(
    val title: String,
    val description: String? = null,
    val portfolioUrl: String,
)

@Serializable
data class ProjectSubmission(
    val id: String,
    val pathId: String,
    val userId: String,
    val title: String,
    val description: String? = null,
    val portfolioUrl: String,
    val status: String,
    val feedback: String? = null,
    val submittedAt: String,
    val reviewedAt: String? = null,
)

/** Limites do backend (SubmitProjectRequest @Size + PortfolioUrl https). */
const val MAX_PROJECT_TITLE_LENGTH = 200
const val MAX_PROJECT_DESCRIPTION_LENGTH = 2000
const val MAX_PORTFOLIO_URL_LENGTH = 500
