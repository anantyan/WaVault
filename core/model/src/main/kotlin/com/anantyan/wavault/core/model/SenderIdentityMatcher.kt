package com.anantyan.wavault.core.model

object SenderIdentityMatcher {

    fun isOutgoing(
        sender: String?,
        roomOverride: String?,
        ownerPhoneNumber: String,
        ownerDisplayName: String,
    ): Boolean {
        val rawSender = sender?.takeIf { it.isNotBlank() } ?: return false

        val normalizedOverride = roomOverride?.let(::normalizeLabel).orEmpty()
        if (normalizedOverride.isNotEmpty()) {
            val normalizedSender = normalizeLabel(rawSender)
            return normalizedSender.isNotEmpty() &&
                normalizedSender.equals(normalizedOverride, ignoreCase = true)
        }

        val trimmedPhone = ownerPhoneNumber.trim()
        val trimmedName = ownerDisplayName.trim()
        var hasGlobalRule = false

        if (trimmedPhone.isNotEmpty()) {
            hasGlobalRule = true
            if (phonesMatch(rawSender, trimmedPhone)) {
                return true
            }
        }

        if (trimmedName.isNotEmpty()) {
            hasGlobalRule = true
            val normalizedSender = normalizeLabel(rawSender)
            val normalizedOwnerName = normalizeLabel(trimmedName)
            if (normalizedSender.isNotEmpty() &&
                normalizedOwnerName.isNotEmpty() &&
                normalizedSender.equals(normalizedOwnerName, ignoreCase = true)
            ) {
                return true
            }
        }

        if (!hasGlobalRule) {
            val normalizedSender = normalizeLabel(rawSender)
            return normalizedSender.equals("You", ignoreCase = true) ||
                normalizedSender.equals("Anda", ignoreCase = true)
        }

        return false
    }

    fun normalizeLabel(label: String): String =
        label.trim().removePrefix("~").trim()

    fun canonicalPhoneDigits(raw: String): String {
        val digits = buildString(raw.length) {
            for (ch in raw) {
                if (ch in '0'..'9') append(ch)
            }
        }
        return if (digits.startsWith("08")) {
            "62" + digits.substring(1)
        } else {
            digits
        }
    }

    private fun phonesMatch(sender: String, ownerPhone: String): Boolean {
        val canonicalSender = canonicalPhoneDigits(sender)
        val canonicalOwner = canonicalPhoneDigits(ownerPhone)
        if (canonicalSender.isEmpty() || canonicalOwner.isEmpty()) return false
        if (canonicalSender == canonicalOwner) return true

        val minLen = minOf(canonicalSender.length, canonicalOwner.length)
        if (minLen >= 8) {
            val suffixLen = minOf(9, minLen)
            return canonicalSender.takeLast(suffixLen) == canonicalOwner.takeLast(suffixLen)
        }
        return false
    }
}
