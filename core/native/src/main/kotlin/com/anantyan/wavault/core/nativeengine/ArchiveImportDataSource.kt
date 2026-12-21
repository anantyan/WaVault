package com.anantyan.wavault.core.nativeengine

import com.anantyan.wavault.core.model.MediaType
import com.anantyan.wavault.core.model.ParsedChatMessage
import java.io.File

data class ExtractedArchive(
    val chatTxtFile: File,
    val mediaFiles: List<File>,
)

data class ParseSummary(
    val processedLines: Int,
    val parsedMessages: Int,
    val lastMessagePreview: String?,
    val lastMessageEpoch: Long,
    val skippedDuplicates: Int = 0,
)

enum class DeltaStatus {
    UP_TO_DATE,
    COMPATIBLE,
    INCOMPATIBLE,
}

data class MessageAnchor(
    val sequenceIndex: Int,
    val timestampEpoch: Long,
    val sender: String?,
    val content: String,
    val mediaRelativePath: String?,
    val mediaType: MediaType,
)

data class DeltaConfig(
    val existingMessageCount: Int,
    val existingMediaMessageCount: Int,
    val firstMessage: MessageAnchor,
    val tailMessages: List<MessageAnchor>,
)

data class DeltaProbeResult(
    val status: DeltaStatus,
    val totalMessages: Int,
    val newMessages: Int,
    val processedLines: Int,
    val lastMessagePreview: String?,
    val lastMessageEpoch: Long,
    val skippedDuplicates: Int = 0,
)

interface ArchiveImportDataSource {
    suspend fun extractZip(zipFile: File, destDir: File): ExtractedArchive

    suspend fun extractZipIncremental(zipFile: File, destDir: File): ExtractedArchive

    suspend fun extractTranscriptOnly(zipFile: File, destDir: File): File

    suspend fun probeDelta(
        transcriptFile: File,
        mediaDir: File?,
        zoneId: String,
        config: DeltaConfig,
    ): DeltaProbeResult

    suspend fun parseTranscript(
        transcriptFile: File,
        mediaDir: File?,
        zoneId: String,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: suspend (List<ParsedChatMessage>) -> Unit,
    ): ParseSummary

    suspend fun parseTranscriptFrom(
        transcriptFile: File,
        mediaDir: File?,
        zoneId: String,
        skipMessages: Int,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: suspend (List<ParsedChatMessage>) -> Unit,
    ): ParseSummary

    companion object {
        const val DEFAULT_BATCH_SIZE: Int = 2_000
    }
}
