package com.anantyan.wavault.core.model

import androidx.compose.runtime.Immutable

enum class MessagePlaceholderType {
    EMPTY_OR_UNAVAILABLE,
    VIEW_ONCE_OR_CALL,
    MEDIA_OMITTED,
    DELETED,
}

@Immutable
data class FormattedMessageContent(
    val displayText: String,
    val isEdited: Boolean = false,
    val editedLabel: String? = null,
    val placeholderType: MessagePlaceholderType? = null,
    val hasOmittedMedia: Boolean = false,
)

object MessageContentFormatter {

    private val INVISIBLE_REGEX =
        Regex("[\\u200E\\u200F\\uFEFF\\u202A-\\u202E\\u2066-\\u2069]")

    private val EDITED_ID_REGEX = Regex(
        pattern = "<pesan(?:\\s+ini)?\\s+diedit>",
        option = RegexOption.IGNORE_CASE,
    )

    private val EDITED_EN_REGEX = Regex(
        pattern = "<this\\s+message\\s+was\\s+edited>",
        option = RegexOption.IGNORE_CASE,
    )

    private val ANY_EDITED_REGEX = Regex(
        pattern = "<(?:pesan(?:\\s+ini)?\\s+diedit|this\\s+message\\s+was\\s+edited)>",
        option = RegexOption.IGNORE_CASE,
    )

    private val ANDROID_MEDIA_REGEX = Regex(
        pattern = "^[^\\r\\n]+?\\s*\\((?:file attached|file terlampir)\\)(?:\\r?\\n([\\s\\S]*))?$",
        option = RegexOption.IGNORE_CASE,
    )

    private val IOS_MEDIA_REGEX = Regex(
        pattern = "^<(?:attached|terlampir):\\s*[^\\r\\n>]+>(?:\\r?\\n([\\s\\S]*))?$",
        option = RegexOption.IGNORE_CASE,
    )

    private val DELETED_PHRASES = setOf(
        "pesan ini dihapus",
        "anda menghapus pesan ini",
        "this message was deleted",
        "you deleted this message",
    )

    private val OMITTED_PHRASES = setOf(
        "media tidak disertakan",
        "media omitted",
        "image omitted",
        "video omitted",
        "audio omitted",
        "sticker omitted",
        "document omitted",
        "gif omitted",
    )

    private val OMITTED_BRACKETED_REGEX = Regex(
        pattern = """(?:<\s*(?:media\s+tidak\s+disertakan|media\s+omitted|(?:image|video|audio|sticker|document|gif)\s+omitted)\s*>|\[\s*(?:media\s+tidak\s+disertakan|media\s+omitted|(?:image|video|audio|sticker|document|gif)\s+omitted)\s*\])""",
        option = RegexOption.IGNORE_CASE,
    )

    fun format(
        rawContent: String,
        mediaType: MediaType = MediaType.NONE,
    ): FormattedMessageContent {
        var working = rawContent.replace(INVISIBLE_REGEX, "")

        if (mediaType != MediaType.NONE) {
            working = stripMediaMarker(working)
        }

        var editedLabel: String? = null
        if (EDITED_ID_REGEX.containsMatchIn(working)) {
            editedLabel = "Diedit"
        } else if (EDITED_EN_REGEX.containsMatchIn(working)) {
            editedLabel = "Edited"
        }
        val isEdited = editedLabel != null
        if (isEdited) {
            working = stripEditedMarkers(working)
        }

        if (mediaType == MediaType.NONE) {
            val (withoutOmitted, hasOmittedMedia) = stripOmittedMediaMarkers(working)
            val omittedTrimmed = withoutOmitted.trim()

            if (hasOmittedMedia) {
                return if (omittedTrimmed.isEmpty()) {
                    FormattedMessageContent(
                        displayText = "Media tidak disertakan",
                        isEdited = isEdited,
                        editedLabel = editedLabel,
                        placeholderType = MessagePlaceholderType.MEDIA_OMITTED,
                        hasOmittedMedia = true,
                    )
                } else {
                    FormattedMessageContent(
                        displayText = omittedTrimmed,
                        isEdited = isEdited,
                        editedLabel = editedLabel,
                        placeholderType = null,
                        hasOmittedMedia = true,
                    )
                }
            }

            val trimmed = working.trim()

            if (trimmed.isEmpty()) {
                return FormattedMessageContent(
                    displayText = "Pesan kosong / media sekali lihat",
                    isEdited = isEdited,
                    editedLabel = editedLabel,
                    placeholderType = MessagePlaceholderType.EMPTY_OR_UNAVAILABLE,
                )
            }

            if (trimmed.equals("null", ignoreCase = true)) {
                return FormattedMessageContent(
                    displayText = "Media sekali lihat atau panggilan",
                    isEdited = isEdited,
                    editedLabel = editedLabel,
                    placeholderType = MessagePlaceholderType.VIEW_ONCE_OR_CALL,
                )
            }

            val unwrapped = unwrapBrackets(trimmed)
            val normalizedPhrase = unwrapped.trimEnd('.').lowercase()

            if (normalizedPhrase in DELETED_PHRASES) {
                return FormattedMessageContent(
                    displayText = unwrapped,
                    isEdited = isEdited,
                    editedLabel = editedLabel,
                    placeholderType = MessagePlaceholderType.DELETED,
                )
            }

            return FormattedMessageContent(
                displayText = trimmed,
                isEdited = isEdited,
                editedLabel = editedLabel,
                placeholderType = null,
            )
        }

        return FormattedMessageContent(
            displayText = working.trim(),
            isEdited = isEdited,
            editedLabel = editedLabel,
            placeholderType = null,
        )
    }

    private fun stripMediaMarker(text: String): String {
        val trimmedStart = text.trimStart()
        val androidMatch = ANDROID_MEDIA_REGEX.matchEntire(trimmedStart)
        if (androidMatch != null) {
            return androidMatch.groupValues[1]
        }
        val iosMatch = IOS_MEDIA_REGEX.matchEntire(trimmedStart)
        if (iosMatch != null) {
            return iosMatch.groupValues[1]
        }
        return text
    }

    private fun stripOmittedMediaMarkers(text: String): Pair<String, Boolean> {
        var found = false
        val cleanedLines = ArrayList<String>()
        for (line in text.split('\n')) {
            val withoutCr = line.trimEnd('\r')
            val lineNormalized = unwrapBrackets(withoutCr.trim()).trimEnd('.').lowercase()
            when {
                lineNormalized in OMITTED_PHRASES -> {
                    found = true
                }

                OMITTED_BRACKETED_REGEX.containsMatchIn(withoutCr) -> {
                    found = true
                    val stripped = withoutCr
                        .replace(OMITTED_BRACKETED_REGEX, " ")
                        .replace(Regex(" {2,}"), " ")
                        .trim()
                    if (stripped.isNotEmpty()) {
                        cleanedLines.add(stripped)
                    }
                }

                else -> cleanedLines.add(withoutCr)
            }
        }
        return cleanedLines.joinToString("\n").trim() to found
    }

    private fun stripEditedMarkers(text: String): String {
        val cleanedLines = ArrayList<String>()
        for (line in text.split('\n')) {
            val withoutCr = line.trimEnd('\r')
            if (!ANY_EDITED_REGEX.containsMatchIn(withoutCr)) {
                cleanedLines.add(withoutCr)
            } else {
                val stripped = withoutCr
                    .replace(ANY_EDITED_REGEX, " ")
                    .replace(Regex(" {2,}"), " ")
                    .trim()
                if (stripped.isNotEmpty()) {
                    cleanedLines.add(stripped)
                }
            }
        }
        return cleanedLines.joinToString("\n").trim()
    }

    private fun unwrapBrackets(value: String): String =
        value
            .removeSurrounding("<", ">")
            .removeSurrounding("[", "]")
            .trim()
}
