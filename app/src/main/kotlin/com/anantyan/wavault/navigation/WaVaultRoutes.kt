package com.anantyan.wavault.navigation

import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class ChatDetailRoute(
    val roomId: Long,
    val targetMessageId: Long? = null,
)

@Serializable
data class SearchRoute(
    val roomId: Long? = null,
)

@Serializable
data object AnalyticsRoute

@Serializable
data object SettingsRoute
