package com.markreader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppLanguageTest {

    private val tags = listOf("en", "de", "pt-BR", "ru")

    @Test
    fun `a tag the system reports matches by tag, then by language`() {
        assertEquals("pt-BR", AppLanguage.matchTag("pt-BR", tags))
        assertEquals("en", AppLanguage.matchTag("en-US", tags))
        assertEquals("en", AppLanguage.matchTag("en-GB", tags))
        assertEquals("de", AppLanguage.matchTag("de-AT", tags))
        assertNull(AppLanguage.matchTag("ja", tags))
    }

    @Test
    fun `each language is named in its own language`() {
        assertEquals("Deutsch", AppLanguage.displayName("de"))
        assertEquals("Português (Brasil)", AppLanguage.displayName("pt-BR"))
    }
}
