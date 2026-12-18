package com.anantyan.wavault.core.model

import androidx.compose.runtime.Immutable

@Immutable
data class ChatRoom(
    val id: Long,
    val title: String,
    val mySenderName: String?,
    val messageCount: Int,
    val lastMessagePreview: String?,
    val lastMessageEpoch: Long,
    val mediaDirPath: String?,
    val createdAtEpoch: Long,
)
