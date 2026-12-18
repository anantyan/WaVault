package com.anantyan.wavault.feature.analytics

import androidx.compose.runtime.Immutable
import java.io.Closeable

enum class ExtractedCategory(val label: String) {
    DATE_TIME("Tanggal"),
    PHONE("Telepon"),
    URL("URL"),
    EMAIL("Email"),
    ADDRESS("Alamat"),
}

@Immutable
data class ExtractedEntityRecord(
    val id: String,
    val roomId: Long,
    val roomTitle: String,
    val messageId: Long,
    val sender: String?,
    val timestampEpoch: Long,
    val category: ExtractedCategory,
    val extractedText: String,
    val snippet: String,
)

data class ExtractionInputMessage(
    val roomId: Long,
    val roomTitle: String,
    val messageId: Long,
    val sender: String?,
    val timestampEpoch: Long,
    val content: String,
)

interface EntityExtractorEngine : Closeable {
    suspend fun extract(messages: List<ExtractionInputMessage>): List<ExtractedEntityRecord>
}
