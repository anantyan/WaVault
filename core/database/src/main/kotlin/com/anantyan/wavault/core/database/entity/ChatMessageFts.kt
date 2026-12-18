package com.anantyan.wavault.core.database.entity

import androidx.room.Entity
import androidx.room.Fts4

@Fts4(contentEntity = ChatMessageEntity::class)
@Entity(tableName = "chat_messages_fts")
data class ChatMessageFts(
    val sender: String?,
    val content: String,
)
