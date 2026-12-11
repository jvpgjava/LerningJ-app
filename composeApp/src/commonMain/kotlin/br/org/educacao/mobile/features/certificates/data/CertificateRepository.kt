package br.org.educacao.mobile.features.certificates.data

import br.org.educacao.mobile.core.network.ApiError
import br.org.educacao.mobile.core.network.ApiResult
import br.org.educacao.mobile.core.network.bodyChecked
import br.org.educacao.mobile.core.network.checkSuccess
import br.org.educacao.mobile.core.network.runApi
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Certificados do aluno (E08). Lista, detalhe, download do PDF e
 * opt-in/out de compartilhamento exigem autenticação: sem token
 * (M02 pendente), devolvem [ApiError.Unauthorized] sem tocar na rede.
 * A verificação por código é pública e não exige token.
 */
interface CertificateRepository {
    suspend fun myCertificates(): ApiResult<List<Certificate>>
    suspend fun certificate(certificateId: String): ApiResult<Certificate>
    suspend fun downloadPdf(certificateId: String): ApiResult<ByteArray>
    suspend fun setShared(certificateId: String, shared: Boolean): ApiResult<Certificate>
    suspend fun verify(code: String): ApiResult<CertificateVerification>
}

class KtorCertificateRepository(
    private val client: HttpClient,
    private val tokenProvider: AccessTokenProvider,
) : CertificateRepository {

    private suspend fun requireAuth(): ApiResult<Nothing>? =
        if (tokenProvider.accessToken() == null) {
            ApiResult.Failure(ApiError.Unauthorized)
        } else {
            null
        }

    override suspend fun myCertificates(): ApiResult<List<Certificate>> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/me/certificates").bodyChecked()
        }
    }

    override suspend fun certificate(certificateId: String): ApiResult<Certificate> {
        requireAuth()?.let { return it }
        return runApi {
            client.get("/api/v1/me/certificates/$certificateId").bodyChecked()
        }
    }

    override suspend fun downloadPdf(certificateId: String): ApiResult<ByteArray> {
        requireAuth()?.let { return it }
        return runApi {
            val response = client.get("/api/v1/me/certificates/$certificateId/download")
            response.checkSuccess()
            response.body<ByteArray>()
        }
    }

    override suspend fun setShared(certificateId: String, shared: Boolean): ApiResult<Certificate> {
        requireAuth()?.let { return it }
        return runApi {
            client.post("/api/v1/me/certificates/$certificateId/share") {
                contentType(ContentType.Application.Json)
                setBody(ShareCertificateRequest(shared))
            }.bodyChecked()
        }
    }

    override suspend fun verify(code: String): ApiResult<CertificateVerification> {
        if (code.isBlank()) {
            return ApiResult.Failure(ApiError.Validation("Informe o código do certificado."))
        }
        return runApi {
            client.get("/api/v1/certificates/verify/$code").bodyChecked()
        }
    }
}
