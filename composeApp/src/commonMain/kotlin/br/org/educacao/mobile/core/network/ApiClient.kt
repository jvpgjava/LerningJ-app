package br.org.educacao.mobile.core.network

import br.org.educacao.mobile.core.config.AppConfig
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

fun createHttpClient(config: AppConfig, engine: HttpClientEngine? = null): HttpClient {
    val client = if (engine != null) HttpClient(engine) else HttpClient()
    return client.config {
        install(ContentNegotiation) {
            json(
                Json {
                    ignoreUnknownKeys = true
                    isLenient = false
                },
            )
        }
        install(HttpTimeout) {
            connectTimeoutMillis = config.connectTimeoutMillis
            requestTimeoutMillis = config.requestTimeoutMillis
        }
        defaultRequest {
            url(config.baseUrl)
        }
    }
}

suspend fun <T> runApi(block: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(block())
    } catch (e: io.ktor.client.plugins.HttpRequestTimeoutException) {
        ApiResult.Failure(ApiError.Timeout)
    } catch (e: kotlinx.serialization.SerializationException) {
        ApiResult.Failure(ApiError.Serialization)
    } catch (e: io.ktor.client.plugins.ResponseException) {
        ApiResult.Failure(ApiError.Http(e.response.status.value))
    } catch (e: kotlinx.io.IOException) {
        ApiResult.Failure(ApiError.Network)
    } catch (_: Exception) {
        ApiResult.Failure(ApiError.Unknown)
    }
