package com.anantyan.wavault.core.model

import androidx.compose.runtime.Immutable
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.Locale

@Immutable
data class VCardPhone(
    val number: String,
    val label: String? = null,
    val whatsappId: String? = null,
)

@Immutable
data class VCardField(
    val value: String,
    val label: String? = null,
)

@Immutable
class VCardContact(
    val fullName: String,
    val organization: String? = null,
    val title: String? = null,
    val phones: List<VCardPhone> = emptyList(),
    val emails: List<VCardField> = emptyList(),
    val note: String? = null,
    val photoBytes: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is VCardContact) return false
        return fullName == other.fullName &&
            organization == other.organization &&
            title == other.title &&
            phones == other.phones &&
            emails == other.emails &&
            note == other.note &&
            ((photoBytes == null && other.photoBytes == null) ||
                (photoBytes != null && other.photoBytes != null && photoBytes.contentEquals(other.photoBytes)))
    }

    override fun hashCode(): Int {
        var result = fullName.hashCode()
        result = 31 * result + (organization?.hashCode() ?: 0)
        result = 31 * result + (title?.hashCode() ?: 0)
        result = 31 * result + phones.hashCode()
        result = 31 * result + emails.hashCode()
        result = 31 * result + (note?.hashCode() ?: 0)
        result = 31 * result + (photoBytes?.contentHashCode() ?: 0)
        return result
    }
}

object VCardParser {

    private const val MAX_PHOTO_BASE64_CHARS = 2_500_000

    private val VCARD_HEADER_REGEX = Regex(
        pattern = """^(?:item\d+\.)?(?:BEGIN|END|VERSION|FN|N|NICKNAME|ORG|TITLE|TEL|EMAIL|ADR|URL|NOTE|BDAY|PHOTO|REV|UID|PRODID|CATEGORIES|IMPP|SOCIALPROFILE|X-[A-Z0-9-]+)(?:;[^:]*)?:.*""",
        option = RegexOption.IGNORE_CASE,
    )

    private val PHOTO_HEADER_REGEX = Regex(
        pattern = """^(?:item\d+\.)?PHOTO(?:;[^:]*)?:.*""",
        option = RegexOption.IGNORE_CASE,
    )

    fun parse(
        rawText: String,
        fallbackName: String = "Kontak",
    ): List<VCardContact> {
        if (rawText.isBlank()) return emptyList()

        val normalized = rawText
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace('\r', '\n')

        val logicalLines = unfoldLines(normalized)
        val cards = ArrayList<List<String>>()
        var currentCard: ArrayList<String>? = null

        for (line in logicalLines) {
            val trimmedUpper = line.trim().uppercase(Locale.ENGLISH)
            when (trimmedUpper) {
                "BEGIN:VCARD" -> currentCard = ArrayList()
                "END:VCARD" -> {
                    currentCard?.let { if (it.isNotEmpty()) cards.add(it) }
                    currentCard = null
                }

                else -> currentCard?.add(line)
            }
        }

        if (cards.isEmpty()) return emptyList()

        val fallback = fallbackName.trim().ifBlank { "Kontak" }
        return cards.map { cardLines -> parseSingleCard(cardLines, fallback) }
    }

    private fun unfoldLines(normalized: String): List<String> {
        val result = ArrayList<String>()
        for (rawLine in normalized.split('\n')) {
            if (result.isNotEmpty() && (rawLine.startsWith(' ') || rawLine.startsWith('\t'))) {
                result[result.lastIndex] = result.last() + rawLine.substring(1)
                continue
            }
            if (result.isNotEmpty() && isQuotedPrintableContinuation(result.last())) {
                result[result.lastIndex] = result.last().dropLast(1) + rawLine
                continue
            }
            // WhatsApp Android exports multi-line PHOTO;BASE64 payloads without leading spaces.
            if (result.isNotEmpty() &&
                PHOTO_HEADER_REGEX.matches(result.last()) &&
                rawLine.isNotBlank() &&
                !VCARD_HEADER_REGEX.matches(rawLine)
            ) {
                result[result.lastIndex] = result.last() + rawLine.trim()
                continue
            }
            result.add(rawLine)
        }
        return result
    }

    private fun isQuotedPrintableContinuation(line: String): Boolean {
        val header = line.substringBefore(':', "")
        return line.endsWith('=') && header.uppercase(Locale.ENGLISH).contains("QUOTED-PRINTABLE")
    }

    private data class ParsedProperty(
        val group: String?,
        val name: String,
        val params: List<String>,
        val value: String,
    )

    private fun parsePropertyLine(line: String): ParsedProperty? {
        val colonIdx = line.indexOf(':')
        if (colonIdx <= 0) return null
        val header = line.substring(0, colonIdx)
        val value = line.substring(colonIdx + 1)

        val parts = header.split(';')
        val rawName = parts.firstOrNull()?.trim().orEmpty()
        if (rawName.isEmpty()) return null

        val dotIdx = rawName.indexOf('.')
        val group = if (dotIdx > 0) rawName.substring(0, dotIdx).lowercase(Locale.ENGLISH) else null
        val propName = if (dotIdx > 0) rawName.substring(dotIdx + 1) else rawName

        return ParsedProperty(
            group = group,
            name = propName.uppercase(Locale.ENGLISH),
            params = parts.drop(1).map { it.trim() },
            value = value,
        )
    }

    private fun parseSingleCard(
        lines: List<String>,
        fallbackName: String,
    ): VCardContact {
        val parsed = lines.mapNotNull(::parsePropertyLine)
        val groupLabels = HashMap<String, String>()
        for (prop in parsed) {
            if (prop.group != null && prop.name == "X-ABLABEL") {
                val cleaned = cleanAbLabel(decodePropertyValue(prop.value, prop.params))
                if (cleaned.isNotEmpty()) {
                    groupLabels[prop.group] = cleaned
                }
            }
        }

        var fullName: String? = null
        var structuredName: String? = null
        var organization: String? = null
        var title: String? = null
        val phones = ArrayList<VCardPhone>()
        val emails = ArrayList<VCardField>()
        var note: String? = null
        var photoBytes: ByteArray? = null

        for (prop in parsed) {
            when (prop.name) {
                "FN" -> {
                    val decoded = decodePropertyValue(prop.value, prop.params).trim()
                    if (decoded.isNotEmpty()) fullName = decoded
                }

                "N" -> {
                    val decoded = decodePropertyValue(prop.value, prop.params)
                    val formatted = formatStructuredName(decoded)
                    if (formatted.isNotEmpty()) structuredName = formatted
                }

                "ORG" -> {
                    val decoded = decodePropertyValue(prop.value, prop.params)
                        .split(';')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .joinToString(" • ")
                    if (decoded.isNotEmpty()) organization = decoded
                }

                "TITLE" -> {
                    val decoded = decodePropertyValue(prop.value, prop.params).trim()
                    if (decoded.isNotEmpty()) title = decoded
                }

                "TEL" -> {
                    val number = decodePropertyValue(prop.value, prop.params).trim()
                    if (number.isNotEmpty()) {
                        val waid = extractParam(prop.params, "WAID")
                        val label = prop.group?.let(groupLabels::get) ?: resolveTypeLabel(prop.params)
                        phones.add(VCardPhone(number = number, label = label, whatsappId = waid))
                    }
                }

                "EMAIL" -> {
                    val address = decodePropertyValue(prop.value, prop.params).trim()
                    if (address.isNotEmpty()) {
                        val label = prop.group?.let(groupLabels::get) ?: resolveTypeLabel(prop.params)
                        emails.add(VCardField(value = address, label = label))
                    }
                }

                "NOTE" -> {
                    val decoded = decodePropertyValue(prop.value, prop.params).trim()
                    if (decoded.isNotEmpty()) note = decoded
                }

                "PHOTO" -> {
                    if (photoBytes == null) {
                        photoBytes = decodePhotoBytes(prop.value, prop.params)
                    }
                }
            }
        }

        val resolvedName = fullName ?: structuredName ?: fallbackName
        return VCardContact(
            fullName = resolvedName,
            organization = organization,
            title = title,
            phones = phones,
            emails = emails,
            note = note,
            photoBytes = photoBytes,
        )
    }

    private fun decodePhotoBytes(value: String, params: List<String>): ByteArray? {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return null

        val isBase64Param = params.any { p ->
            val u = p.uppercase(Locale.ENGLISH)
            u == "BASE64" || u == "ENCODING=B" || u == "ENCODING=BASE64"
        }

        val base64Payload = when {
            trimmed.startsWith("data:", ignoreCase = true) -> {
                val markerIdx = trimmed.indexOf("base64,", ignoreCase = true)
                if (markerIdx < 0) return null
                trimmed.substring(markerIdx + 7)
            }

            isBase64Param -> trimmed
            else -> return null
        }

        if (base64Payload.length > MAX_PHOTO_BASE64_CHARS) return null

        return runCatching {
            val decoded = Base64.getMimeDecoder().decode(base64Payload)
            decoded.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun decodePropertyValue(raw: String, params: List<String>): String {
        val isQuotedPrintable = params.any {
            it.equals("ENCODING=QUOTED-PRINTABLE", ignoreCase = true) ||
                it.equals("QUOTED-PRINTABLE", ignoreCase = true)
        }
        val decoded = if (isQuotedPrintable) decodeQuotedPrintable(raw) else raw
        return unescapeVCardText(decoded)
    }

    private fun decodeQuotedPrintable(input: String): String {
        val out = ByteArrayOutputStream(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (ch == '=' && i + 2 < input.length) {
                val hex = input.substring(i + 1, i + 3)
                val byteVal = hex.toIntOrNull(16)
                if (byteVal != null) {
                    out.write(byteVal)
                    i += 3
                    continue
                }
            }
            out.write(ch.code)
            i++
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun unescapeVCardText(input: String): String =
        input
            .replace("\\n", "\n")
            .replace("\\N", "\n")
            .replace("\\,", ",")
            .replace("\\;", ";")
            .replace("\\\\", "\\")

    private fun formatStructuredName(raw: String): String {
        val parts = raw.split(';')
        val family = parts.getOrNull(0)?.trim().orEmpty()
        val given = parts.getOrNull(1)?.trim().orEmpty()
        val middle = parts.getOrNull(2)?.trim().orEmpty()
        val prefix = parts.getOrNull(3)?.trim().orEmpty()
        val suffix = parts.getOrNull(4)?.trim().orEmpty()
        return listOf(prefix, given, middle, family, suffix)
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    private fun extractParam(params: List<String>, targetKey: String): String? {
        val prefix = "$targetKey="
        return params.firstNotNullOfOrNull { param ->
            if (param.startsWith(prefix, ignoreCase = true)) {
                param.substring(prefix.length).trim().takeIf { it.isNotEmpty() }
            } else {
                null
            }
        }
    }

    private fun resolveTypeLabel(params: List<String>): String? {
        val rawTypes = params.flatMap { param ->
            val cleaned = if (param.startsWith("TYPE=", ignoreCase = true)) {
                param.substring(5)
            } else if (!param.contains('=')) {
                param
            } else {
                ""
            }
            cleaned.split(',').map { it.trim().uppercase(Locale.ENGLISH) }
        }
        for (token in rawTypes) {
            when (token) {
                "CELL", "MOBILE", "IPHONE" -> return "Ponsel"
                "HOME" -> return "Rumah"
                "WORK" -> return "Kantor"
                "MAIN" -> return "Utama"
                "FAX" -> return "Faks"
                "OTHER" -> return "Lainnya"
            }
        }
        return null
    }

    private fun cleanAbLabel(raw: String): String =
        raw.trim()
            .removePrefix("_\$!<")
            .removeSuffix(">!\$_")
            .trim()
            .let { label ->
                when (label.lowercase(Locale.ENGLISH)) {
                    "mobile" -> "Ponsel"
                    "home" -> "Rumah"
                    "work" -> "Kantor"
                    "main" -> "Utama"
                    "other" -> "Lainnya"
                    else -> label
                }
            }
}
