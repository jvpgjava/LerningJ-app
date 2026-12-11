package br.org.educacao.mobile.features.creator.data

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.bodyChecked
import br.org.educacao.mobile.core.network.runApi
import br.org.educacao.mobile.core.session.AccessTokenProvider
import br.org.educacao.mobile.features.catalog.data.CourseSummary
import io.ktor.client.HttpClient
import io.ktor.client.request.get

/**
 * Creator Studio leve (leitura): painel, cursos próprios, métricas, materiais
 * e download autorizado. Criação/edição de cursos e upload de materiais ficam
 * para a web (M08: Creator Studio completo é prioritariamente web).
 * Exige autenticação: sem token (M02 pendente), devolve [ApiError.Unauthorized]
 * sem tocar na rede.
 */
interface CreatorRepository {
    suspend fun dashboard(): ApiResult<Dashboard>
    suspend fun myCourses(): ApiResult<List<CourseSummary>>
    suspend fun metrics(courseId: String): ApiResult<CourseMetrics>
    suspend fun materials(courseId: String): ApiResult<List<Material>>
    suspend fun indexStatus(courseId: String): ApiResult<List<IndexStatus>>
    suspend fun downloadUrl(materialId: String): ApiResult<Download>
}

class KtorCreatorRepository(
    private val client: HttpClient,
    private val tokenProvider: AccessTokenProvider,
) : CreatorRepository {

    private suspend fun requireAuth(): ApiResult<Nothing>? =
        if (tokenProvider.accessToken() == null) {
            ApiResult.Failure(ApiError.Unauthorized)
        } else {
            null
        }

    override suspend fun dashboard(): ApiResult<Dashboard> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/creator/dashboard").bodyChecked()
        }
    }

    override suspend fun myCourses(): ApiResult<List<CourseSummary>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/creator/courses").bodyChecked()
        }
    }

    override suspend fun metrics(courseId: String): ApiResult<CourseMetrics> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/creator/courses/$courseId/metrics").bodyChecked()
        }
    }

    override suspend fun materials(courseId: String): ApiResult<List<Material>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/creator/courses/$courseId/materials").bodyChecked()
        }
    }

    override suspend fun indexStatus(courseId: String): ApiResult<List<IndexStatus>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/creator/courses/$courseId/index-status").bodyChecked()
        }
    }

    override suspend fun downloadUrl(materialId: String): ApiResult<Download> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/materials/$materialId/download").bodyChecked()
        }
    }
}
