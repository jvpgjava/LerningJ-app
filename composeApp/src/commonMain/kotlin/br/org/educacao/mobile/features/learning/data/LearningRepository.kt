package br.org.educacao.mobile.features.learning.data

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.bodyChecked
import br.org.educacao.mobile.core.network.checkSuccess
import br.org.educacao.mobile.core.network.runApi
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Matrículas gratuitas. Exige autenticação: sem token (M02 pendente), devolve
 * [ApiError.Unauthorized] sem tocar na rede.
 */
interface EnrollmentRepository {
    suspend fun enroll(courseId: String): ApiResult<Enrollment>
    suspend fun cancel(courseId: String): ApiResult<Unit>
    suspend fun myEnrollments(): ApiResult<List<Enrollment>>
}

class KtorEnrollmentRepository(
    private val client: HttpClient,
    private val tokenProvider: AccessTokenProvider,
) : EnrollmentRepository {

    private suspend fun requireAuth(): ApiResult<Nothing>? =
        if (tokenProvider.accessToken() == null) {
            ApiResult.Failure(ApiError.Unauthorized)
        } else {
            null
        }

    override suspend fun enroll(courseId: String): ApiResult<Enrollment> {
        requireAuth()?.let { return it }
        return runApi {
            client.post("/api/v1/courses/$courseId/enrollments").bodyChecked()
        }
    }

    override suspend fun cancel(courseId: String): ApiResult<Unit> {
        requireAuth()?.let { return it }
        return runApi {
            client.delete("/api/v1/courses/$courseId/enrollments").checkSuccess()
        }
    }

    override suspend fun myEnrollments(): ApiResult<List<Enrollment>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/me/enrollments").bodyChecked()
        }
    }
}

interface LearningRepository {
    suspend fun progress(lessonId: String): ApiResult<Progress>
    suspend fun saveProgress(lessonId: String, positionSeconds: Int, completed: Boolean?): ApiResult<Progress>
    suspend fun createNote(lessonId: String, content: String): ApiResult<Note>
    suspend fun notes(): ApiResult<List<Note>>
    suspend fun updateNote(noteId: String, content: String): ApiResult<Note>
    suspend fun deleteNote(noteId: String): ApiResult<Unit>
    suspend fun addBookmark(lessonId: String): ApiResult<Unit>
    suspend fun removeBookmark(lessonId: String): ApiResult<Unit>
    suspend fun bookmarks(): ApiResult<List<String>>
}

class KtorLearningRepository(
    private val client: HttpClient,
    private val tokenProvider: AccessTokenProvider,
) : LearningRepository {

    private suspend fun requireAuth(): ApiResult<Nothing>? =
        if (tokenProvider.accessToken() == null) {
            ApiResult.Failure(ApiError.Unauthorized)
        } else {
            null
        }

    override suspend fun progress(lessonId: String): ApiResult<Progress> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/lessons/$lessonId/progress").bodyChecked()
        }
    }

    override suspend fun saveProgress(
        lessonId: String,
        positionSeconds: Int,
        completed: Boolean?,
    ): ApiResult<Progress> {
        requireAuth()?.let { return it }
        return runApi {
            client.put("/api/v1/lessons/$lessonId/progress") {
                contentType(ContentType.Application.Json)
                setBody(UpdateProgressRequest(positionSeconds, completed))
            }.bodyChecked()
        }
    }

    override suspend fun createNote(lessonId: String, content: String): ApiResult<Note> {
        if (content.length > MAX_NOTE_LENGTH) {
            return ApiResult.Failure(
                ApiError.Validation("A nota pode ter no máximo $MAX_NOTE_LENGTH caracteres."),
            )
        }
        requireAuth()?.let { return it }
        return runApi {
            client.post("/api/v1/me/notes") {
                contentType(ContentType.Application.Json)
                setBody(CreateNoteRequest(lessonId, content))
            }.bodyChecked()
        }
    }

    override suspend fun notes(): ApiResult<List<Note>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/me/notes").bodyChecked()
        }
    }

    override suspend fun updateNote(noteId: String, content: String): ApiResult<Note> {
        if (content.length > MAX_NOTE_LENGTH) {
            return ApiResult.Failure(
                ApiError.Validation("A nota pode ter no máximo $MAX_NOTE_LENGTH caracteres."),
            )
        }
        requireAuth()?.let { return it }
        return runApi {
            client.put("/api/v1/me/notes/$noteId") {
                contentType(ContentType.Application.Json)
                setBody(UpdateNoteRequest(content))
            }.bodyChecked()
        }
    }

    override suspend fun deleteNote(noteId: String): ApiResult<Unit> {
        requireAuth()?.let { return it }
        return runApi {
            client.delete("/api/v1/me/notes/$noteId").checkSuccess()
        }
    }

    override suspend fun addBookmark(lessonId: String): ApiResult<Unit> {
        requireAuth()?.let { return it }
        return runApi {
            client.post("/api/v1/me/bookmarks") {
                contentType(ContentType.Application.Json)
                setBody(BookmarkRequest(lessonId))
            }.checkSuccess()
        }
    }

    override suspend fun removeBookmark(lessonId: String): ApiResult<Unit> {
        requireAuth()?.let { return it }
        return runApi {
            client.delete("/api/v1/me/bookmarks/$lessonId").checkSuccess()
        }
    }

    override suspend fun bookmarks(): ApiResult<List<String>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/me/bookmarks").bodyChecked()
        }
    }
}
