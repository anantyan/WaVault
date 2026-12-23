package com.anantyan.wavault.feature.analytics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalEntityFallbackExtractorTest {

    private fun msg(id: Long, content: String) = ExtractionInputMessage(
        roomId = 1L,
        roomTitle = "Test Room",
        messageId = id,
        sender = "Arya",
        timestampEpoch = 1_772_300_000_000L + (id * 1_000L),
        content = content,
    )

    @Test
    fun `extracts URL email Indonesian phone date time and address cleanly`() {
        val messages = listOf(
            msg(1L, "Cek detail di https://example.com/dekor, atau email tim@wedding.id."),
            msg(2L, "Hubungi +62 812-3456-7890 atau 081234567890 untuk konfirmasi."),
            msg(3L, "Acara tanggal 17 Agustus 2026 atau 26/01/2026, rapat besok jam 10, loading pukul 14:30."),
            msg(4L, "Lokasi di Jl. Sudirman No. 45, dekat gedung utama."),
        )

        val extracted = LocalEntityFallbackExtractor.extract(messages)

        val urls = extracted.filter { it.category == ExtractedCategory.URL }.map { it.extractedText }
        assertEquals(listOf("https://example.com/dekor"), urls)

        val emails = extracted.filter { it.category == ExtractedCategory.EMAIL }.map { it.extractedText }
        assertEquals(listOf("tim@wedding.id"), emails)

        val phones = extracted.filter { it.category == ExtractedCategory.PHONE }.map { it.extractedText }
        assertTrue("Expected +62 812-3456-7890 in $phones", phones.contains("+62 812-3456-7890"))
        assertTrue("Expected 081234567890 in $phones", phones.contains("081234567890"))

        val dates = extracted.filter { it.category == ExtractedCategory.DATE_TIME }.map { it.extractedText }
        assertTrue("Expected 17 Agustus 2026 in $dates", dates.any { it.equals("17 Agustus 2026", ignoreCase = true) })
        assertTrue("Expected 26/01/2026 in $dates", dates.contains("26/01/2026"))
        assertTrue("Expected besok jam 10 in $dates", dates.any { it.equals("besok jam 10", ignoreCase = true) })
        assertTrue("Expected pukul 14:30 in $dates", dates.any { it.equals("pukul 14:30", ignoreCase = true) })

        val addresses = extracted.filter { it.category == ExtractedCategory.ADDRESS }.map { it.extractedText }
        assertTrue("Expected Jl. Sudirman No. 45 in $addresses", addresses.any { it.contains("Jl. Sudirman No. 45") })
    }

    @Test
    fun `deduplicates per message ignores short digits and skips noisy empty messages`() {
        val messages = listOf(
            msg(10L, "https://example.com/a https://example.com/a 08123 https://example.com/081234567890"),
            msg(11L, "   "),
            msg(12L, "Halo apa kabar semuanya"),
        )
        val extracted = LocalEntityFallbackExtractor.extract(messages)

        val urls = extracted.filter { it.category == ExtractedCategory.URL }.map { it.extractedText }
        assertEquals(listOf("https://example.com/a", "https://example.com/081234567890"), urls)

        val phones = extracted.filter { it.category == ExtractedCategory.PHONE }
        assertFalse("Phone regex must not extract digits inside URL or short numbers: $phones", phones.isNotEmpty())
    }
}
