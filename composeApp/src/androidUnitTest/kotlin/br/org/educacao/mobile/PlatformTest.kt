package br.org.educacao.mobile

import br.org.educacao.mobile.core.platformName
import kotlin.test.Test
import kotlin.test.assertEquals

class PlatformTest {

    @Test
    fun androidPlatformName() {
        assertEquals("Android", platformName())
    }
}
