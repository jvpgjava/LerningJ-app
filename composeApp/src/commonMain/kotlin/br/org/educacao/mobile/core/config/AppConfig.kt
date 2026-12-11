package br.org.educacao.mobile.core.config

data class AppConfig(
    val baseUrl: String,
    val connectTimeoutMillis: Long = 10_000,
    val requestTimeoutMillis: Long = 30_000,
) {
    init {
        require(baseUrl.isNotBlank()) { "baseUrl must not be blank" }
        require(!baseUrl.endsWith("/")) { "baseUrl must not end with /" }
        require(connectTimeoutMillis > 0) { "connectTimeoutMillis must be positive" }
        require(requestTimeoutMillis > 0) { "requestTimeoutMillis must be positive" }
    }

    companion object {
        const val DEFAULT_BASE_URL = "http://localhost:8080"

        fun default(): AppConfig = AppConfig(baseUrl = DEFAULT_BASE_URL)
    }
}
