package com.anantyan.wavault.core.parser

import com.anantyan.wavault.core.model.DocumentFileSupport
import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.ParsedChatMessage
import java.io.BufferedReader
import java.time.ZoneId

data class ParseSummary(
    val processedLines: Int,
    val parsedMessages: Int,
    val lastMessagePreview: String?,
    val lastMessageEpoch: Long,
)

class StreamingWhatsAppParser(
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    @PublishedApi
    internal class PendingMessage(
        val sequenceIndex: Int,
        val timestampRaw: String,
        val timestampEpoch: Long,
        val sender: String?,
        initialContent: String,
    ) {
        val content: StringBuilder = StringBuilder(initialContent)
    }

    inline fun parse(
        reader: BufferedReader,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: (List<ParsedChatMessage>) -> Unit,
    ): ParseSummary {
        require(batchSize > 0) { "batchSize must be positive" }

        val batch = ArrayList<ParsedChatMessage>(batchSize)
        var pending: PendingMessage? = null
        var processedLines = 0
        var parsedMessages = 0
        var nextSequenceIndex = 0
        var lastMessagePreview: String? = null
        var lastMessageEpoch = 0L

        reader.useLines { lines ->
            for (rawLine in lines) {
                processedLines++
                val cleanedLine = stripInvisible(rawLine)
                val header = matchHeader(cleanedLine)
                if (header != null) {
                    pending?.let { current ->
                        val finalized = finalizeMessage(current)
                        if (shouldEmit(finalized)) {
                            val emitted = finalized.copy(sequenceIndex = nextSequenceIndex++)
                            batch.add(emitted)
                            parsedMessages++
                            lastMessagePreview = previewOf(emitted.content)
                            lastMessageEpoch = emitted.timestampEpoch
                            if (batch.size >= batchSize) {
                                onBatch(batch.toList())
                                batch.clear()
                            }
                        }
                    }

                    val (sender, body) = splitSenderAndBody(header.remainder)
                    pending = PendingMessage(
                        sequenceIndex = 0,
                        timestampRaw = header.timestampRaw,
                        timestampEpoch = header.timestampEpoch,
                        sender = sender,
                        initialContent = body,
                    )
                } else if (pending != null) {
                    pending.content.append('\n').append(cleanedLine)
                }
            }
        }

        pending?.let { current ->
            val finalized = finalizeMessage(current)
            if (shouldEmit(finalized)) {
                val emitted = finalized.copy(sequenceIndex = nextSequenceIndex++)
                batch.add(emitted)
                parsedMessages++
                lastMessagePreview = previewOf(emitted.content)
                lastMessageEpoch = emitted.timestampEpoch
            }
        }

        if (batch.isNotEmpty()) {
            onBatch(batch.toList())
            batch.clear()
        }

        return ParseSummary(
            processedLines = processedLines,
            parsedMessages = parsedMessages,
            lastMessagePreview = lastMessagePreview,
            lastMessageEpoch = lastMessageEpoch,
        )
    }

    @PublishedApi
    internal data class HeaderMatch(
        val timestampRaw: String,
        val timestampEpoch: Long,
        val remainder: String,
    )

    @PublishedApi
    internal fun previewOf(text: String): String = text.take(PREVIEW_MAX_LENGTH)

    @PublishedApi
    internal fun stripInvisible(line: String): String =
        line.replace(INVISIBLE_REGEX, "")

    @PublishedApi
    internal fun matchHeader(cleanedLine: String): HeaderMatch? {
        val match = ANDROID_HEADER_REGEX.matchEntire(cleanedLine)
            ?: IOS_HEADER_REGEX.matchEntire(cleanedLine)
            ?: return null

        val datePart = match.groupValues[1]
        val timePart = match.groupValues[2]
        val remainder = match.groupValues[3]
        val timestampRaw = DateParser.normalizeTimestamp("$datePart, $timePart")
        val epoch = DateParser.parseToEpochMillis(timestampRaw, zoneId = zoneId) ?: return null

        return HeaderMatch(
            timestampRaw = timestampRaw,
            timestampEpoch = epoch,
            remainder = remainder,
        )
    }

    @PublishedApi
    internal fun splitSenderAndBody(remainder: String): Pair<String?, String> {
        val colonIndex = remainder.indexOf(": ")
        return if (colonIndex > 0) {
            remainder.substring(0, colonIndex) to remainder.substring(colonIndex + 2)
        } else {
            null to remainder
        }
    }

    @PublishedApi
    internal fun shouldEmit(message: ParsedChatMessage): Boolean =
        !(message.sender == null && message.content.isBlank() && message.mediaType == MediaType.NONE)

    @PublishedApi
    internal fun finalizeMessage(pending: PendingMessage): ParsedChatMessage {
        val content = pending.content.toString()
        val (relativePath, mediaType) = detectMedia(content)
        return ParsedChatMessage(
            sequenceIndex = pending.sequenceIndex,
            timestampRaw = pending.timestampRaw,
            timestampEpoch = pending.timestampEpoch,
            sender = pending.sender,
            content = content,
            mediaRelativePath = relativePath,
            mediaType = mediaType,
        )
    }

    internal fun detectMedia(content: String): Pair<String?, MediaType> {
        val androidMatch = ANDROID_MEDIA_REGEX.matchEntire(content)
        if (androidMatch != null) {
            val fileName = androidMatch.groupValues[1].trim()
            return fileName to classifyMediaType(fileName)
        }
        val iosMatch = IOS_MEDIA_REGEX.matchEntire(content)
        if (iosMatch != null) {
            val fileName = iosMatch.groupValues[1].trim()
            return fileName to classifyMediaType(fileName)
        }
        return null to MediaType.NONE
    }

    internal fun classifyMediaType(fileName: String): MediaType =
        DocumentFileSupport.classifyMediaType(fileName)

    companion object {
        const val DEFAULT_BATCH_SIZE: Int = 500
        private const val PREVIEW_MAX_LENGTH: Int = 140

        private val INVISIBLE_REGEX =
            Regex("[\\u200E\\u200F\\uFEFF\\u202A-\\u202E\\u2066-\\u2069]")

        private val ANDROID_HEADER_REGEX = Regex(
            pattern = "^(\\d{1,4}[./-]\\d{1,2}[./-]\\d{2,4}),?\\s+(\\d{1,2}[:.]\\d{2}(?:[:.]\\d{2})?(?:[\\u202F\\u00A0\\s]*(?:am|pm|a\\.m\\.|p\\.m\\.))?)\\s+-\\s+(.*)$",
            option = RegexOption.IGNORE_CASE,
        )

        private val IOS_HEADER_REGEX = Regex(
            pattern = "^\\[(\\d{1,4}[./-]\\d{1,2}[./-]\\d{2,4}),?\\s+(\\d{1,2}[:.]\\d{2}(?:[:.]\\d{2})?(?:[\\u202F\\u00A0\\s]*(?:am|pm|a\\.m\\.|p\\.m\\.))?)]\\s+(.*)$",
            option = RegexOption.IGNORE_CASE,
        )

        private val ANDROID_MEDIA_REGEX = Regex(
            pattern = "^([^\\r\\n]+?)\\s*\\((?:file attached|file terlampir)\\)(?:\\r?\\n([\\s\\S]*))?$",
            option = RegexOption.IGNORE_CASE,
        )

        private val IOS_MEDIA_REGEX = Regex(
            pattern = "^<(?:attached|terlampir):\\s*([^\\r\\n>]+)>(?:\\r?\\n([\\s\\S]*))?$",
            option = RegexOption.IGNORE_CASE,
        )
    }
}
