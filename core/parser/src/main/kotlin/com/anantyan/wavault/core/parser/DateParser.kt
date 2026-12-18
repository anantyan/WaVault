package com.anantyan.wavault.core.parser

import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

object DateParser {

    private val invisibleRegex = Regex("[\\u200E\\u200F\\uFEFF\\u202A-\\u202E\\u2066-\\u2069]")
    private val spaceSeparatorRegex = Regex("[\\u202F\\u00A0\\s]+")
    private val amPmRegex = Regex("(?i)\\s*(a\\.m\\.|p\\.m\\.|am|pm)$")

    private val dayFirstFormatters: List<DateTimeFormatter> = listOf(
        "d/M/yyyy H:mm",
        "d/M/yyyy H:mm:ss",
        "d/M/yyyy H.mm",
        "d/M/yyyy H.mm.ss",
        "d/M/yy H:mm",
        "d/M/yy H:mm:ss",
        "d/M/yy H.mm",
        "d/M/yy H.mm.ss",
        "d/M/yyyy h:mm a",
        "d/M/yyyy h:mm:ss a",
        "d/M/yyyy h.mm a",
        "d/M/yyyy h.mm.ss a",
        "d/M/yy h:mm a",
        "d/M/yy h:mm:ss a",
        "d/M/yy h.mm a",
        "d/M/yy h.mm.ss a",
        "d.M.yyyy H:mm",
        "d.M.yyyy H:mm:ss",
        "d.M.yyyy H.mm",
        "d.M.yyyy H.mm.ss",
        "d.M.yy H:mm",
        "d.M.yy H:mm:ss",
        "yyyy-M-d H:mm",
        "yyyy-M-d H:mm:ss",
        "yyyy-M-d h:mm a",
        "yyyy-M-d h:mm:ss a",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    private val monthFirstFormatters: List<DateTimeFormatter> = listOf(
        "M/d/yy h:mm a",
        "M/d/yy h:mm:ss a",
        "M/d/yy h.mm a",
        "M/d/yy h.mm.ss a",
        "M/d/yyyy h:mm a",
        "M/d/yyyy h:mm:ss a",
        "M/d/yy H:mm",
        "M/d/yy H:mm:ss",
        "M/d/yyyy H:mm",
        "M/d/yyyy H:mm:ss",
    ).map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    fun normalizeTimestamp(raw: String): String {
        val noInvisible = raw.replace(invisibleRegex, "")
        val collapsed = noInvisible
            .replace(",", " ")
            .replace(spaceSeparatorRegex, " ")
            .trim()
        return amPmRegex.replace(collapsed) { match ->
            val token = match.groupValues[1].lowercase(Locale.ENGLISH)
            if (token.startsWith("a")) " AM" else " PM"
        }.trim()
    }

    fun parseToEpochMillis(
        raw: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
        preferMonthFirst: Boolean = false,
    ): Long? {
        val normalized = normalizeTimestamp(raw)
        if (normalized.isEmpty()) return null

        val ordered = if (preferMonthFirst) {
            monthFirstFormatters + dayFirstFormatters
        } else {
            dayFirstFormatters + monthFirstFormatters
        }

        for (formatter in ordered) {
            try {
                val dateTime = LocalDateTime.parse(normalized, formatter)
                return dateTime.atZone(zoneId).toInstant().toEpochMilli()
            } catch (_: DateTimeParseException) {
                // Try next supported WhatsApp timestamp format.
            }
        }
        return null
    }
}
