package br.org.educacao.mobile.features.paths.data

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.bodyChecked
import br.org.educacao.mobile.core.network.runApi
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Trilhas e projetos do aluno (E07). A lista de trilhas publicadas é
 * pública; o resto exige autenticação e, sem token (M02 pendente),
 * devolve [ApiError.Unauthorized] sem tocar na rede.
 */
interface PathRepository {
    suspend fun paths(): ApiResult<List<LearningPath>>
    suspend fun path(pathId: String): ApiResult<LearningPath>
    suspend fun pathCourses(pathId: String): ApiResult<List<PathCourse>>
    suspend fun pathProgress(pathId: String): ApiResult<PathProgress>
    suspend fun submitProject(pathId: String, request: SubmitProjectRequest): ApiResult<ProjectSubmission>
}

class KtorPathRepository(
    private val client: HttpClient,
    private val tokenProvider: AccessTokenProvider,
) : PathRepository {

    private suspend fun requireAuth(): ApiResult<Nothing>? =
        if (tokenProvider.accessToken() == null) {
            ApiResult.Failure(ApiError.Unauthorized)
        } else {
            null
        }

    override suspend fun paths(): ApiResult<List<LearningPath>> {
        return runApi {
            client.get("/api/v1/paths").bodyChecked()
        }
    }

    override suspend fun path(pathId: String): ApiResult<LearningPath> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/paths/$pathId").bodyChecked()
        }
    }

    override suspend fun pathCourses(pathId: String): ApiResult<List<PathCourse>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/paths/$pathId/courses").bodyChecked()
        }
    }

    override suspend fun pathProgress(pathId: String): ApiResult<PathProgress> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/paths/$pathId/progress").bodyChecked()
        }
    }

    override suspend fun submitProject(
        pathId: String,
        request: SubmitProjectRequest,
    ): ApiResult<ProjectSubmission> {
        validateProject(request)?.let { return ApiResult.Failure(it) }
        requireAuth()?.let { return it }
        return runApi {
            client.post("/api/v1/paths/$pathId/projects") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.bodyChecked()
        }
    }

    /**
     * Guarda no cliente espelhando o backend; o servidor continua sendo a
     * autoridade (a URL só é validada por formato — https, sem rede local —
     * e o servidor nunca a busca).
     */
    private fun validateProject(request: SubmitProjectRequest): ApiError.Validation? =
        when {
            request.title.isBlank() ->
                ApiError.Validation("O título do projeto é obrigatório.")
            request.title.length > MAX_PROJECT_TITLE_LENGTH ->
                ApiError.Validation("O título pode ter no máximo $MAX_PROJECT_TITLE_LENGTH caracteres.")
            (request.description?.length ?: 0) > MAX_PROJECT_DESCRIPTION_LENGTH ->
                ApiError.Validation("A descrição pode ter no máximo $MAX_PROJECT_DESCRIPTION_LENGTH caracteres.")
            request.portfolioUrl.length > MAX_PORTFOLIO_URL_LENGTH ->
                ApiError.Validation("A URL pode ter no máximo $MAX_PORTFOLIO_URL_LENGTH caracteres.")
            !request.portfolioUrl.startsWith("https://") ->
                ApiError.Validation("A URL do portfólio precisa começar com https://.")
            else -> null
        }
}
