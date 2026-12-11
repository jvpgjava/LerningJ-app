package br.org.educacao.mobile.features.creator.data

import kotlinx.serialization.Serializable

/**
 * DTOs do Creator Studio, campo a campo conforme os records do
 * education-service (StudioResponses, MaterialResponse, DownloadResponse).
 * UUIDs e Instants são Strings.
 */
@Serializable
data class DashboardCourse(
    val id: String,
    val slug: String,
    val title: String,
    val status: String,
)

@Serializable
data class Dashboard(
    val draft: Long,
    val inReview: Long,
    val approved: Long,
    val published: Long,
    val archived: Long,
    val pendingReviews: Long,
    val totalEnrollments: Long,
    val totalCompletions: Long,
    val recentCourses: List<DashboardCourse> = emptyList(),
)

@Serializable
data class CourseMetrics(
    val courseId: String,
    val enrollments: Long,
    val activeEnrollments: Long,
    val completions: Long,
    val averageProgressPercent: Double,
    val lessons: Long,
    val materialsValidated: Long,
    val materialsQuarantined: Long,
)

@Serializable
data class Material(
    val id: String,
    val courseId: String,
    val fileName: String,
    val sizeBytes: Long,
    val mimeType: String,
    val license: String? = null,
    val indexEligible: Boolean,
    val status: String,
    val createdAt: String,
)

@Serializable
data class IndexStatus(
    val materialId: String,
    val fileName: String,
    val status: String,
    val indexEligible: Boolean,
    val indexStatus: String,
)

@Serializable
data class Download(
    val downloadUrl: String,
    val expiresAt: String,
)

/** Formata tamanho em bytes para exibição (B/KB/MB). */
fun formatSize(sizeBytes: Long): String =
    when {
        sizeBytes < 1024 -> "$sizeBytes B"
        sizeBytes < 1024 * 1024 -> "${sizeBytes / 1024} KB"
        else -> "%.1f MB".format(sizeBytes.toDouble() / (1024 * 1024))
    }
