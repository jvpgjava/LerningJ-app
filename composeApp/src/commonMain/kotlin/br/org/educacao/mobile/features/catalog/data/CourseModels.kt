package br.org.educacao.mobile.features.catalog.data

import kotlinx.serialization.Serializable

/**
 * DTOs do catálogo público, campo a campo conforme os records do
 * education-service (adapters/in/web/v1/dto/response). UUIDs e Instants são
 * Strings: o backend serializa UUID como string e Instant como ISO-8601.
 * Campos ausentes no JSON ficam null (o backend omite nulos).
 */
@Serializable
data class CourseSummary(
    val id: String,
    val slug: String,
    val title: String,
    val description: String? = null,
    val level: String? = null,
    val workloadHours: Int? = null,
    val coverUrl: String? = null,
    val ownerId: String,
    val status: String,
    val version: Int,
)

@Serializable
data class Tag(
    val id: String,
    val slug: String,
    val name: String,
)

@Serializable
data class Category(
    val id: String,
    val slug: String,
    val name: String,
)

@Serializable
data class CourseBlock(
    val id: String,
    val kind: String,
    val content: String,
    val position: Int,
)

@Serializable
data class CourseLesson(
    val id: String,
    val title: String,
    val position: Int,
    val kind: String,
    val version: Int,
    val blocks: List<CourseBlock> = emptyList(),
)

@Serializable
data class CourseModule(
    val id: String,
    val title: String,
    val position: Int,
    val version: Int,
    val lessons: List<CourseLesson> = emptyList(),
)

@Serializable
data class CourseDetail(
    val id: String,
    val slug: String,
    val title: String,
    val description: String? = null,
    val level: String? = null,
    val workloadHours: Int? = null,
    val coverUrl: String? = null,
    val categorySlug: String? = null,
    val ownerId: String,
    val status: String,
    val version: Int,
    val objectives: List<String> = emptyList(),
    val prerequisites: List<String> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val modules: List<CourseModule> = emptyList(),
    val scheduledAt: String? = null,
)

@Serializable
data class PageResponse<T>(
    val items: List<T>,
    val total: Long,
    val page: Int,
    val size: Int,
)

enum class CourseLevel(val apiValue: String) {
    BEGINNER("BEGINNER"),
    INTERMEDIATE("INTERMEDIATE"),
    ADVANCED("ADVANCED"),
    ALL("ALL"),
}

enum class CourseSort(val apiValue: String) {
    CREATED_AT("createdAt"),
    TITLE("title"),
    WORKLOAD_HOURS("workloadHours"),
}
