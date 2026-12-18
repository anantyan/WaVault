package com.anantyan.wavault.core.model

import androidx.compose.runtime.Immutable

@Immutable
data class ParsedChatMessage(
    val sequenceIndex: Int,
    val timestampRaw: String,
    val timestampEpoch: Long,
    val sender: String?,
    val content: String,
    val mediaRelativePath: String?,
    val mediaType: MediaType,
)
