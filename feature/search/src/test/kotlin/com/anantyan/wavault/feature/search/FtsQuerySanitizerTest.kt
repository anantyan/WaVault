package com.anantyan.wavault.feature.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FtsQuerySanitizerTest {

    @Test
    fun sanitize_stripsFtsOperatorsAndAppendsPrefixWildcards() {
        assertEquals("hello* world*", FtsQuerySanitizer.sanitize("Hello, World!"))
        assertEquals("alice* and* bob* or* not* near*", FtsQuerySanitizer.sanitize("Alice AND Bob OR NOT NEAR"))
        assertEquals("invoice* 2025*", FtsQuerySanitizer.sanitize("\"invoice\" (2025)*-+^"))
    }

    @Test
    fun sanitize_preservesUnicodeAndRejectsEmptyOrPunctuationOnly() {
        assertEquals("makan* siang* café*", FtsQuerySanitizer.sanitize("Makan siang café"))
        assertNull(FtsQuerySanitizer.sanitize(""))
        assertNull(FtsQuerySanitizer.sanitize("   ***\"\"()---   "))
    }

    @Test
    fun extractHighlightTokens_deduplicatesLowercaseTokens() {
        assertEquals(
            listOf("meet", "tomorrow"),
            FtsQuerySanitizer.extractHighlightTokens("Meet TOMORROW meet!"),
        )
    }
}
