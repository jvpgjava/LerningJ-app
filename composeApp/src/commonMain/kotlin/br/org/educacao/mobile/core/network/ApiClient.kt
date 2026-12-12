package br.org.educacao.mobile.core.network

import br.org.educacao.mobile.core.config.AppConfig
import br.org.educacao.mobile.core.session.AccessTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.plugin
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

fun createHttpClient(
    config: AppConfig,
    engine: HttpClientEngine? = null,
    tokenProvider: AccessTokenProvider? = null,
): HttpClient {
    val client = if (engine != null) HttpClient(engine) else HttpClient()
    val configured = client.config {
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
    if (tokenProvider != null) {
        configured.plugin(HttpSend).intercept { request ->
            tokenProvider.accessToken()?.let { token ->
                request.headers.append(HttpHeaders.Authorization, "Bearer $token")
            }
            execute(request)
        }
    }
    return configured
}

suspend fun <T> runApi(block: suspend () -> T): ApiResult<T> =
    try {
        ApiResult.Success(block())
    } catch (e: io.ktor.client.plugins.HttpRequestTimeoutException) {
        ApiResult.Failure(ApiError.Timeout)
    } catch (e: kotlinx.serialization.SerializationException) {
        ApiResult.Failure(ApiError.Serialization)
    } catch (e: ContentConvertException) {
        ApiResult.Failure(ApiError.Serialization)
    } catch (e: io.ktor.client.plugins.ResponseException) {
        when (e.response.status) {
            HttpStatusCode.Unauthorized -> ApiResult.Failure(ApiError.Unauthorized)
            HttpStatusCode.Forbidden -> ApiResult.Failure(ApiError.Forbidden)
            else -> ApiResult.Failure(ApiError.Http(e.response.status.value))
        }
    } catch (e: kotlinx.io.IOException) {
        ApiResult.Failure(ApiError.Network)
    } catch (_: Exception) {
        ApiResult.Failure(ApiError.Unknown)
    }

/**
 * Lê o corpo de uma resposta só após validar o status.
 *
 * O Ktor tenta desserializar o corpo antes de validar o status: um erro 404
 * com Problem Details JSON virava JsonConvertException (e um 401 virava
 * Serialization em vez de Unauthorized). Validar aqui mantém o mapeamento
 * de [ApiError] fiel ao status real do backend.
 */
suspend inline fun <reified T> HttpResponse.bodyChecked(): T {
    if (!status.isSuccess()) throw ResponseException(this, "")
    return body()
}

/** Valida o status de respostas sem corpo (ex.: 204 em DELETE). */
fun HttpResponse.checkSuccess() {
    if (!status.isSuccess()) throw ResponseException(this, "")
}

/** Mensagem curta e honesta para exibir na UI a partir de um [ApiError]. */
fun ApiError.userMessage(): String =
    when (this) {
        ApiError.Network -> "Sem conexão. Verifique a rede e tente novamente."
        ApiError.Timeout -> "O servidor demorou a responder. Tente novamente."
        ApiError.Serialization -> "Resposta inesperada do servidor. Tente novamente."
        ApiError.Unauthorized -> "Sua sessão expirou ou você ainda não entrou. Faça login para continuar."
        ApiError.Forbidden -> "Você não tem permissão para esta ação."
        ApiError.Unknown -> "Algo inesperado aconteceu. Tente novamente."
        is ApiError.Http -> "O servidor respondeu com erro $statusCode. Tente novamente."
        is ApiError.Validation -> message
        is ApiError.Problem -> when (code) {
            "quota_exceeded" -> "Limite diário de IA excedido. Tente novamente amanhã."
            "queue_full" -> "Fila do tutor cheia. Tente novamente em instantes."
            "forbidden" -> "Você não tem permissão para esta ação."
            "not_found" -> "Não encontrado. Pode ter sido removido ou pertencer a outra conta."
            "validation_failed", "bad_request" -> "Requisição inválida. Revise o conteúdo e tente novamente."
            "unavailable" -> "Serviço indisponível no momento. Tente novamente."
            else -> "O servidor respondeu com erro $statusCode. Tente novamente."
        }
    }
