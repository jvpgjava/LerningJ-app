package br.org.educacao.mobile.features.assessment.data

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
 * Quizzes e tentativas do aluno (E06). Exige autenticação: sem token
 * (M02 pendente), devolve [ApiError.Unauthorized] sem tocar na rede.
 * O envio é idempotente no servidor: reenviar a mesma tentativa devolve
 * a tentativa já enviada sem duplicar nota.
 */
interface AssessmentRepository {
    suspend fun quizSummary(quizId: String): ApiResult<QuizSummary>
    suspend fun startAttempt(quizId: String): ApiResult<Attempt>
    suspend fun attempt(attemptId: String): ApiResult<Attempt>
    suspend fun submitAttempt(attemptId: String, request: SubmitAttemptRequest): ApiResult<Attempt>
}

class KtorAssessmentRepository(
    private val client: HttpClient,
    private val tokenProvider: AccessTokenProvider,
) : AssessmentRepository {

    private suspend fun requireAuth(): ApiResult<Nothing>? =
        if (tokenProvider.accessToken() == null) {
            ApiResult.Failure(ApiError.Unauthorized)
        } else {
            null
        }

    override suspend fun quizSummary(quizId: String): ApiResult<QuizSummary> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/quizzes/$quizId").bodyChecked()
        }
    }

    override suspend fun startAttempt(quizId: String): ApiResult<Attempt> {
        requireAuth()?.let { return it }
        return runApi {
            client.post("/api/v1/quizzes/$quizId/attempts").bodyChecked()
        }
    }

    override suspend fun attempt(attemptId: String): ApiResult<Attempt> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/attempts/$attemptId").bodyChecked()
        }
    }

    override suspend fun submitAttempt(
        attemptId: String,
        request: SubmitAttemptRequest,
    ): ApiResult<Attempt> {
        val tooLong = request.answers.any {
            (it.answerText?.length ?: 0) > MAX_ANSWER_TEXT_LENGTH
        }
        if (tooLong) {
            return ApiResult.Failure(
                ApiError.Validation(
                    "A resposta pode ter no máximo $MAX_ANSWER_TEXT_LENGTH caracteres.",
                ),
            )
        }
        requireAuth()?.let { return it }
        return runApi {
            client.post("/api/v1/attempts/$attemptId/submit") {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.bodyChecked()
        }
    }
}
