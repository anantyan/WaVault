package com.anantyan.wavault.core.nativeengine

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

interface ArchiveImportDataSource {
    suspend fun extractZip(zipFile: File, destDir: File): ExtractedArchive

    suspend fun parseTranscript(
        transcriptFile: File,
        mediaDir: File?,
        zoneId: String,
        batchSize: Int = DEFAULT_BATCH_SIZE,
        onBatch: suspend (List<ParsedChatMessage>) -> Unit,
    ): ParseSummary

    companion object {
        const val DEFAULT_BATCH_SIZE: Int = 500
    }
}
