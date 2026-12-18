package com.anantyan.wavault.core.database.mapper

import com.anantyan.wavault.core.database.entity.ChatMessageEntity
import com.anantyan.wavault.core.database.entity.ChatRoomEntity
import com.anantyan.wavault.core.model.ChatMessage
import com.anantyan.wavault.core.model.ChatRoom

fun ChatRoomEntity.toDomain(): ChatRoom = ChatRoom(
    id = id,
    title = title,
    mySenderName = mySenderName,
    messageCount = messageCount,
    lastMessagePreview = lastMessagePreview,
    lastMessageEpoch = lastMessageEpoch,
    mediaDirPath = mediaDirPath,
    createdAtEpoch = createdAtEpoch,
)

fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
    id = id,
    roomId = roomId,
    sequenceIndex = sequenceIndex,
    timestampRaw = timestampRaw,
    timestampEpoch = timestampEpoch,
    sender = sender,
    content = content,
    mediaRelativePath = mediaRelativePath,
    mediaType = mediaType,
)
