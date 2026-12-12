package br.org.educacao.mobile.core.network

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Failure(val error: ApiError) : ApiResult<Nothing>
}

sealed interface ApiError {
    data object Network : ApiError
    data object Timeout : ApiError
    data class Http(val statusCode: Int) : ApiError
    data object Serialization : ApiError
    data object Unknown : ApiError
    /** Sem token válido (401, ou sem token disponível no aparelho). */
    data object Unauthorized : ApiError
    /** Autenticado, mas sem privilégio para a operação (403). */
    data object Forbidden : ApiError
    /** Entrada inválida detectada no cliente antes da chamada (ex.: nota > 5000 caracteres). */
    data class Validation(val message: String) : ApiError

    /** RFC 9457 Problem Details com `code` estável (ex.: quota_exceeded, queue_full). */
    data class Problem(val statusCode: Int, val code: String?, val traceId: String? = null) : ApiError
}
