package com.anantyan.wavault.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkSafetyAnalyzerTest {

    @Test
    fun extractLinks_detectsHttpsHttpWwwAndTrimsTrailingPunctuation() {
        val text = "Cek https://docs.google.com/document/d/123, lalu http://info.local/page! " +
            "Atau www.github.com/android/nowinandroid. Email cs@www.domain.com bukan link. " +
            "(lihat https://en.wikipedia.org/wiki/URL_(test))."

        val links = LinkSafetyAnalyzer.extractLinks(text)
        assertEquals(4, links.size)
        assertEquals("https://docs.google.com/document/d/123", links[0].normalizedUrl)
        assertEquals("http://info.local/page", links[1].normalizedUrl)
        assertEquals("www.github.com/android/nowinandroid", links[2].rawText)
        assertEquals("https://www.github.com/android/nowinandroid", links[2].normalizedUrl)
        assertEquals("https://en.wikipedia.org/wiki/URL_(test)", links[3].normalizedUrl)
    }

    @Test
    fun assess_flagsDangerSignalsCorrectly() {
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://192.168.1.50/login").riskLevel)
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://2130706433/login").riskLevel)
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://google.com@evil.com/verify").riskLevel)
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://xn--gogle-1ta.com").riskLevel)
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://аррӏе.com").riskLevel)
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://example.com/app/undangan.apk").riskLevel)
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://claim-hadiah.tk/promo").riskLevel)
        assertEquals(LinkRiskLevel.DANGER, LinkSafetyAnalyzer.assess("https://portal.zip/invoice").riskLevel)
    }

    @Test
    fun assess_flagsCautionForHttpShortenersAndUnknownHttps() {
        val http = LinkSafetyAnalyzer.assess("http://example.com/portal")
        assertEquals(LinkRiskLevel.CAUTION, http.riskLevel)
        assertTrue(http.reasons.any { it.contains("HTTP") })

        val shortener = LinkSafetyAnalyzer.assess("https://bit.ly/3abcXYZ")
        assertEquals(LinkRiskLevel.CAUTION, shortener.riskLevel)
        assertTrue(shortener.reasons.any { it.contains("pemendek", ignoreCase = true) })

        val unknownHttps = LinkSafetyAnalyzer.assess("https://toko-lokal.example")
        assertEquals(LinkRiskLevel.CAUTION, unknownHttps.riskLevel)

        // Subdomain lookalike must NOT pass as trusted domain
        val lookalike = LinkSafetyAnalyzer.assess("https://evil-google.com")
        assertEquals(LinkRiskLevel.CAUTION, lookalike.riskLevel)
    }

    @Test
    fun assess_marksTrustedHttpsDomainsSafe() {
        listOf(
            "https://wa.me/6281234567890",
            "https://docs.google.com/spreadsheets/d/abc",
            "https://github.com/JetBrains/kotlin",
            "https://youtu.be/dQw4w9WgXcQ",
        ).forEach { url ->
            val result = LinkSafetyAnalyzer.assess(url)
            assertEquals("Expected SAFE for $url", LinkRiskLevel.SAFE, result.riskLevel)
        }
    }
}
