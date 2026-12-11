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
}
