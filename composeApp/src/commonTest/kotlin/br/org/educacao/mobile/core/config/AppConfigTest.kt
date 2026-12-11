package br.org.educacao.mobile.core.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class AppConfigTest {

    @Test
    fun defaultUsesLocalGatewayBaseUrl() {
        assertEquals("http://localhost:8080", AppConfig.default().baseUrl)
    }

    @Test
    fun rejectsBlankBaseUrl() {
        assertFailsWith<IllegalArgumentException> {
            AppConfig(baseUrl = "  ")
        }
    }

    @Test
    fun rejectsBaseUrlWithTrailingSlash() {
        assertFailsWith<IllegalArgumentException> {
            AppConfig(baseUrl = "http://localhost:8080/")
        }
    }

    @Test
    fun rejectsNonPositiveTimeouts() {
        assertFailsWith<IllegalArgumentException> {
            AppConfig(baseUrl = "http://localhost:8080", connectTimeoutMillis = 0)
        }
        assertFailsWith<IllegalArgumentException> {
            AppConfig(baseUrl = "http://localhost:8080", requestTimeoutMillis = -1)
        }
    }
}
