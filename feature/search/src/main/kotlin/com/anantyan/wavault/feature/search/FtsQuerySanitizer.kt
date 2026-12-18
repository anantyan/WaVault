package com.anantyan.wavault.feature.search

import java.util.Locale

object FtsQuerySanitizer {

    private val tokenRegex = Regex("[\\p{L}\\p{N}]+")

    fun sanitize(rawQuery: String): String? {
        val tokens = extractHighlightTokens(rawQuery)
        if (tokens.isEmpty()) return null
        return tokens.joinToString(separator = " ") { "$it*" }
    }

    fun extractHighlightTokens(rawQuery: String): List<String> =
        tokenRegex.findAll(rawQuery)
            .map { it.value.lowercase(Locale.ROOT) }
            .filter { it.isNotEmpty() }
            .distinct()
            .toList()
}
