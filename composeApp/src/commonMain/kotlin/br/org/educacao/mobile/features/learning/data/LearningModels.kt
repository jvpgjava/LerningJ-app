package br.org.educacao.mobile.features.learning.data

import kotlinx.serialization.Serializable

/**
 * DTOs de matrícula/aprendizagem, campo a campo conforme os records do
 * education-service (LearningResponses). UUIDs e Instants são Strings.
 */
@Serializable
data class Enrollment(
    val userId: String,
    val courseId: String,
    val courseSlug: String,
    val courseTitle: String,
    val status: String,
    val enrolledAt: String,
    val completedAt: String? = null,
    val progressPercent: Double,
    val lastLessonId: String? = null,
)

@Serializable
data class Progress(
    val userId: String,
    val lessonId: String,
    val courseId: String,
    val positionSeconds: Int,
    val completed: Boolean,
    val updatedAt: String,
)

@Serializable
data class Note(
    val id: String,
    val lessonId: String,
    val content: String,
    val createdAt: String,
    val updatedAt: String,
)

@Serializable
data class UpdateProgressRequest(
    val positionSeconds: Int,
    val completed: Boolean? = null,
)

@Serializable
data class CreateNoteRequest(
    val lessonId: String,
    val content: String,
)

@Serializable
data class UpdateNoteRequest(
    val content: String,
)

@Serializable
data class BookmarkRequest(
    val lessonId: String,
)

/** Limite do backend (CreateNoteRequest @Size(max = 5000)). */
const val MAX_NOTE_LENGTH = 5000
