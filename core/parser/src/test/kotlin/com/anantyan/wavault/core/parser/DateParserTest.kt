package com.anantyan.wavault.core.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class DateParserTest {

    private val utc = ZoneOffset.UTC

    private fun expectedEpoch(
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        second: Int = 0,
    ): Long = LocalDateTime.of(year, month, day, hour, minute, second).toInstant(utc).toEpochMilli()

    @Test
    fun parseToEpochMillis_supports10PlusAndroidAndIosFormats() {
        val cases = listOf(
            // 1. dd/MM/yyyy 24h colon
            "25/12/2024, 14:30" to expectedEpoch(2024, 12, 25, 14, 30),
            // 2. dd/MM/yyyy 24h dot (Indonesian Android)
            "25/12/2024 14.30" to expectedEpoch(2024, 12, 25, 14, 30),
            // 3. dd/MM/yy 24h with seconds (iOS)
            "25/12/24, 14.30.45" to expectedEpoch(2024, 12, 25, 14, 30, 45),
            // 4. dd/MM/yyyy 24h with colon seconds
            "05/01/2025, 08:05:09" to expectedEpoch(2025, 1, 5, 8, 5, 9),
            // 5. M/d/yy 12h with narrow NBSP \u202F
            "12/25/24, 2:30\u202FPM" to expectedEpoch(2024, 12, 25, 14, 30),
            // 6. M/d/yyyy 12h AM with seconds and \u202F (unambiguous day > 12)
            "1/15/2025, 12:05:30\u202FAM" to expectedEpoch(2025, 1, 15, 0, 5, 30),
            // 7. dd/MM/yy 12h lowercase a.m.
            "05/01/24, 9:15 a.m." to expectedEpoch(2024, 1, 5, 9, 15),
            // 8. dd/MM/yyyy 12h p.m. with NBSP \u00A0
            "25/12/2024, 7:45\u00A0p.m." to expectedEpoch(2024, 12, 25, 19, 45),
            // 9. dd.MM.yyyy European dot date 24h
            "25.12.2024, 23:59" to expectedEpoch(2024, 12, 25, 23, 59),
            // 10. yyyy-MM-dd ISO date 24h with seconds
            "2024-12-25 18:05:12" to expectedEpoch(2024, 12, 25, 18, 5, 12),
            // 11. Single-digit day/month 12h iOS dot-time
            "5/1/24, 3.05 pm" to expectedEpoch(2024, 1, 5, 15, 5),
            // 12. Invisible Unicode LRM/BOM markers around timestamp
            "\uFEFF\u200E25/12/2024, 06:00\u200F" to expectedEpoch(2024, 12, 25, 6, 0),
        )

        cases.forEach { (raw, expected) ->
            val parsed = DateParser.parseToEpochMillis(raw, zoneId = utc)
            assertNotNull("Expected timestamp to parse: '$raw'", parsed)
            assertEquals("Mismatch for '$raw'", expected, parsed)
        }
        assertEquals(
            expectedEpoch(2025, 1, 5, 0, 5, 30),
            DateParser.parseToEpochMillis("1/5/2025, 12:05:30\u202FAM", zoneId = utc, preferMonthFirst = true),
        )
    }

    @Test
    fun parseToEpochMillis_returnsNullForInvalidInput() {
        assertNull(DateParser.parseToEpochMillis("", zoneId = utc))
        assertNull(DateParser.parseToEpochMillis("not a timestamp", zoneId = utc))
    }
}
