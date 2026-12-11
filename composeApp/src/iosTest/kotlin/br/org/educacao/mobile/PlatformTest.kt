package br.org.educacao.mobile

import br.org.educacao.mobile.core.platformName
import kotlin.test.Test
import kotlin.test.assertTrue

class PlatformTest {

    @Test
    fun iosPlatformNameStartsWithIos() {
        assertTrue(platformName().startsWith("iOS"))
    }
}
