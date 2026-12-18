package com.anantyan.wavault.core.model

import java.util.Locale

object DocumentFileSupport {

    private val INDONESIAN_LOCALE = Locale.forLanguageTag("id-ID")

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "heic", "bmp")
    private val STICKER_EXTENSIONS = setOf("webp")
    private val VIDEO_EXTENSIONS = setOf("mp4", "3gp", "mkv", "mov", "avi", "webm")
    private val AUDIO_EXTENSIONS = setOf("opus", "ogg", "mp3", "m4a", "aac", "wav", "amr")
    private val DOCUMENT_EXTENSIONS = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "txt", "csv", "json", "xml", "md", "log", "vcf", "kt", "java", "html",
        "zip", "rar", "7z", "apk",
    )

    private val INLINE_TEXT_EXTENSIONS = setOf(
        "txt", "csv", "json", "xml", "md", "log", "kt", "java", "html",
    )

    fun classifyMediaType(fileName: String): MediaType {
        val ext = extensionOf(fileName)
        return when (ext) {
            in IMAGE_EXTENSIONS -> MediaType.IMAGE
            in STICKER_EXTENSIONS -> MediaType.STICKER
            in VIDEO_EXTENSIONS -> MediaType.VIDEO
            in AUDIO_EXTENSIONS -> MediaType.AUDIO
            in DOCUMENT_EXTENSIONS -> MediaType.DOCUMENT
            else -> MediaType.OTHER
        }
    }

    fun mimeTypeForFileName(fileName: String): String = when (extensionOf(fileName)) {
        "pdf" -> "application/pdf"
        "txt", "log", "md", "kt", "java" -> "text/plain"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "xml" -> "application/xml"
        "html" -> "text/html"
        "vcf" -> "text/x-vcard"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "ppt" -> "application/vnd.ms-powerpoint"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "zip" -> "application/zip"
        "rar" -> "application/vnd.rar"
        "7z" -> "application/x-7z-compressed"
        "apk" -> "application/vnd.android.package-archive"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"
        "m4a", "aac" -> "audio/mp4"
        "wav" -> "audio/wav"
        "mp4" -> "video/mp4"
        "3gp" -> "video/3gpp"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "webm" -> "video/webm"
        else -> "application/octet-stream"
    }

    fun extensionBadge(fileName: String): String {
        val ext = extensionOf(fileName)
        return if (ext.isEmpty()) "FILE" else ext.uppercase(Locale.ENGLISH).take(5)
    }

    fun isPdf(fileName: String): Boolean = extensionOf(fileName) == "pdf"

    fun isInlineTextPreviewable(fileName: String): Boolean =
        extensionOf(fileName) in INLINE_TEXT_EXTENSIONS

    fun isApk(fileName: String): Boolean = extensionOf(fileName) == "apk"

    fun isVCard(fileName: String): Boolean = extensionOf(fileName) == "vcf"

    fun sanitizeAttachmentFileName(
        rawName: String?,
        fallbackPrefix: String = "document",
    ): String {
        val normalizedFallback = fallbackPrefix
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .ifBlank { "document" }

        if (rawName.isNullOrBlank()) return normalizedFallback

        val lastSegment = rawName
            .replace('\\', '/')
            .substringAfterLast('/')

        val cleaned = buildString(lastSegment.length) {
            for (ch in lastSegment) {
                when {
                    ch.code < 32 || ch == '\u007F' -> Unit
                    ch in "<>:\"|?*\\/" -> append('_')
                    else -> append(ch)
                }
            }
        }
            .replace(Regex("\\.{2,}"), ".")
            .trim()
            .trim('.')

        if (cleaned.isBlank() || cleaned == "." || cleaned == "..") {
            return normalizedFallback
        }

        if (cleaned.length <= 120) return cleaned

        val dotIdx = cleaned.lastIndexOf('.')
        return if (dotIdx in 1 until cleaned.length - 1) {
            val ext = cleaned.substring(dotIdx).take(12)
            val stem = cleaned.substring(0, dotIdx).take(120 - ext.length)
            "$stem$ext"
        } else {
            cleaned.take(120)
        }
    }

    fun formatFileSizeBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(INDONESIAN_LOCALE, "%.1f KB", bytes / 1024.0)
            bytes < 1024L * 1024L * 1024L -> String.format(INDONESIAN_LOCALE, "%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format(INDONESIAN_LOCALE, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    private fun extensionOf(fileName: String): String =
        fileName.substringAfterLast('.', "").trim().lowercase(Locale.ENGLISH)
}
