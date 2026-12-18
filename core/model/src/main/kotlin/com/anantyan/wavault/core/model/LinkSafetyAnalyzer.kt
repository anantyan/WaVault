package com.anantyan.wavault.core.model

import androidx.compose.runtime.Immutable
import java.net.URI

enum class LinkRiskLevel {
    SAFE,
    CAUTION,
    DANGER,
}

@Immutable
data class DetectedLink(
    val start: Int,
    val end: Int,
    val rawText: String,
    val normalizedUrl: String,
)

@Immutable
data class LinkSafetyAssessment(
    val normalizedUrl: String,
    val host: String,
    val riskLevel: LinkRiskLevel,
    val headline: String,
    val reasons: List<String>,
)

object LinkSafetyAnalyzer {

    private val URL_REGEX = Regex(
        pattern = "(?i)\\b(?:https?://|www\\.)[^\\s<>\\]\"']+",
    )

    private val TRAILING_PUNCTUATION = charArrayOf('.', ',', '!', '?', ':', ';')

    private val EXECUTABLE_EXTENSIONS = setOf("apk", "exe", "bat", "msi", "scr")

    private val HIGH_RISK_TLDS = setOf(
        "zip", "mov", "tk", "ml", "ga", "cf", "gq", "top", "click", "xyz",
    )

    private val SHORTENER_HOSTS = setOf(
        "bit.ly",
        "tinyurl.com",
        "t.co",
        "s.id",
        "is.gd",
        "rebrand.ly",
        "cutt.ly",
        "ow.ly",
        "rb.gy",
        "lnkd.in",
    )

    private val TRUSTED_HTTPS_DOMAINS = setOf(
        "whatsapp.com",
        "wa.me",
        "google.com",
        "youtube.com",
        "youtu.be",
        "github.com",
        "docs.google.com",
        "drive.google.com",
        "linkedin.com",
        "instagram.com",
        "wikipedia.org",
        "android.com",
        "kotlinlang.org",
    )

    private val IPV4_REGEX = Regex("^(\\d{1,3}\\.){3}\\d{1,3}$")
    private val DECIMAL_OR_HEX_IP_REGEX = Regex("^(?:\\d+|0x[0-9a-f]+)(?:\\.(?:\\d+|0x[0-9a-f]+))*$", RegexOption.IGNORE_CASE)

    fun extractLinks(text: String): List<DetectedLink> {
        if (text.isEmpty()) return emptyList()
        val detected = ArrayList<DetectedLink>()
        for (match in URL_REGEX.findAll(text)) {
            val start = match.range.first
            // Skip www. embedded inside an email address (e.g. info@www.example.com)
            if (start > 0 && text[start - 1] == '@') continue

            val trimmedRaw = trimTrailingPunctuation(match.value)
            if (trimmedRaw.isEmpty()) continue

            val normalized = normalizeUrlScheme(trimmedRaw)
            detected.add(
                DetectedLink(
                    start = start,
                    end = start + trimmedRaw.length,
                    rawText = trimmedRaw,
                    normalizedUrl = normalized,
                ),
            )
        }
        return detected
    }

    fun assess(rawUrl: String): LinkSafetyAssessment {
        val normalizedUrl = normalizeUrlScheme(rawUrl.trim())
        val parsed = parseUrlParts(normalizedUrl)
        val host = parsed.host
        val lowerHost = host.lowercase()

        val dangerReasons = ArrayList<String>()
        val cautionReasons = ArrayList<String>()

        if (parsed.hasUserInfo) {
            dangerReasons += "Mengandung kredensial (@) di alamat domain, pola umum penipuan tautan."
        }
        if (host.isEmpty()) {
            dangerReasons += "Format alamat domain tautan tidak valid atau tersembunyi."
        } else {
            if (isIpLiteralHost(lowerHost)) {
                dangerReasons += "Menggunakan alamat IP langsung ($host), bukan nama domain resmi."
            }
            if (hasPunycodeOrNonAscii(host)) {
                dangerReasons += "Domain menggunakan Punycode (xn--) atau karakter non-ASCII (potensi phishing homograph)."
            }
            val tld = lowerHost.substringAfterLast('.', "")
            if (tld in HIGH_RISK_TLDS) {
                dangerReasons += "Akhiran domain .$tld berisiko tinggi dan sering disalahgunakan."
            }
        }

        val pathExt = extractPathExtension(parsed.path)
        if (pathExt in EXECUTABLE_EXTENSIONS) {
            dangerReasons += "Tautan mengarah ke berkas instalasi/eksekusi berisiko (.$pathExt)."
        }

        if (dangerReasons.isNotEmpty()) {
            return LinkSafetyAssessment(
                normalizedUrl = normalizedUrl,
                host = host.ifEmpty { rawUrl },
                riskLevel = LinkRiskLevel.DANGER,
                headline = "Berisiko Tinggi",
                reasons = dangerReasons,
            )
        }

        if (parsed.scheme == "http") {
            cautionReasons += "Menggunakan koneksi HTTP tanpa enkripsi TLS; data dapat disadap di jaringan."
        }
        if (matchesDomainOrSubdomain(lowerHost, SHORTENER_HOSTS)) {
            cautionReasons += "Menggunakan pemendek tautan ($host); alamat tujuan asli tersembunyi."
        }

        val isTrustedDomain = matchesDomainOrSubdomain(lowerHost, TRUSTED_HTTPS_DOMAINS)
        if (cautionReasons.isEmpty() && parsed.scheme == "https" && isTrustedDomain) {
            return LinkSafetyAssessment(
                normalizedUrl = normalizedUrl,
                host = host,
                riskLevel = LinkRiskLevel.SAFE,
                headline = "Terlihat Aman",
                reasons = listOf(
                    "Menggunakan koneksi HTTPS terenkripsi.",
                    "Domain ($host) termasuk sumber umum tepercaya.",
                ),
            )
        }

        if (cautionReasons.isEmpty()) {
            cautionReasons += "Menggunakan HTTPS, namun domain ($host) tidak ada di daftar tepercaya offline."
            cautionReasons += "Pastikan Anda mengenali pengirim sebelum membuka atau memasukkan data pribadi."
        }

        return LinkSafetyAssessment(
            normalizedUrl = normalizedUrl,
            host = host,
            riskLevel = LinkRiskLevel.CAUTION,
            headline = "Perlu Waspada",
            reasons = cautionReasons,
        )
    }

    private fun trimTrailingPunctuation(raw: String): String {
        var end = raw.length
        while (end > 0) {
            val ch = raw[end - 1]
            if (ch in TRAILING_PUNCTUATION) {
                end--
            } else if (ch == ')') {
                val slice = raw.substring(0, end)
                val openCount = slice.count { it == '(' }
                val closeCount = slice.count { it == ')' }
                if (closeCount > openCount) {
                    end--
                } else {
                    break
                }
            } else {
                break
            }
        }
        return raw.substring(0, end)
    }

    private fun normalizeUrlScheme(raw: String): String = when {
        raw.startsWith("https://", ignoreCase = true) -> "https://" + raw.substring(8)
        raw.startsWith("http://", ignoreCase = true) -> "http://" + raw.substring(7)
        raw.startsWith("www.", ignoreCase = true) -> "https://$raw"
        else -> raw
    }

    private data class ParsedUrlParts(
        val scheme: String,
        val host: String,
        val path: String,
        val hasUserInfo: Boolean,
    )

    private fun parseUrlParts(normalizedUrl: String): ParsedUrlParts {
        val schemeEnd = normalizedUrl.indexOf("://")
        val scheme = if (schemeEnd > 0) normalizedUrl.substring(0, schemeEnd).lowercase() else ""
        val afterScheme = if (schemeEnd >= 0) normalizedUrl.substring(schemeEnd + 3) else normalizedUrl

        val authorityEnd = afterScheme.indexOfAny(charArrayOf('/', '?', '#')).let {
            if (it >= 0) it else afterScheme.length
        }
        val rawAuthority = afterScheme.substring(0, authorityEnd)
        val remainder = afterScheme.substring(authorityEnd)
        val rawPath = remainder.substringBefore('?').substringBefore('#')

        val uri = runCatching { URI(normalizedUrl) }.getOrNull()
        val hasUserInfo = rawAuthority.contains('@') || !uri?.rawUserInfo.isNullOrEmpty()
        val hostWithoutUserInfo = rawAuthority.substringAfterLast('@')
        val host = when {
            hostWithoutUserInfo.startsWith("[") -> {
                hostWithoutUserInfo.substringBefore(']').plus("]").takeIf { hostWithoutUserInfo.contains(']') }
                    ?: hostWithoutUserInfo
            }

            else -> hostWithoutUserInfo.substringBefore(':')
        }.trim()

        return ParsedUrlParts(
            scheme = scheme,
            host = host,
            path = rawPath,
            hasUserInfo = hasUserInfo,
        )
    }

    private fun isIpLiteralHost(lowerHost: String): Boolean {
        if (lowerHost.startsWith("[") || lowerHost.contains(':')) return true
        if (IPV4_REGEX.matches(lowerHost)) return true
        return DECIMAL_OR_HEX_IP_REGEX.matches(lowerHost)
    }

    private fun hasPunycodeOrNonAscii(host: String): Boolean {
        if (host.any { it.code > 127 }) return true
        return host.lowercase().split('.').any { it.startsWith("xn--") }
    }

    private fun extractPathExtension(path: String): String {
        val lastSegment = path.substringAfterLast('/', "")
        val dotIndex = lastSegment.lastIndexOf('.')
        return if (dotIndex > 0 && dotIndex < lastSegment.length - 1) {
            lastSegment.substring(dotIndex + 1).lowercase()
        } else {
            ""
        }
    }

    private fun matchesDomainOrSubdomain(lowerHost: String, domains: Set<String>): Boolean {
        if (lowerHost.isEmpty()) return false
        return domains.any { domain ->
            lowerHost == domain || lowerHost.endsWith(".$domain")
        }
    }
}
