package com.anantyan.wavault.core.model

import androidx.compose.runtime.Immutable

const val MIN_FONT_SCALE = 0.85f
const val MAX_FONT_SCALE = 1.30f

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

@Immutable
data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val fontScale: Float = 1.0f,
    val biometricLockEnabled: Boolean = false,
    val ownerPhoneNumber: String = "",
    val ownerDisplayName: String = "",
)
