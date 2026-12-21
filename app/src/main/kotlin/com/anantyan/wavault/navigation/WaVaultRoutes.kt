package com.anantyan.wavault.navigation

import com.anantyan.wavault.core.model.AttachmentViewerKind
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class ChatDetailRoute(
    val roomId: Long,
    val targetMessageId: Long? = null,
)

@Serializable
data class AttachmentViewerRoute(
    val kind: AttachmentViewerKind,
    val filePath: String,
    val sender: String? = null,
)

@Serializable
data class SearchRoute(
    val roomId: Long? = null,
)

@Serializable
data object AnalyticsRoute

@Serializable
data object SettingsRoute
