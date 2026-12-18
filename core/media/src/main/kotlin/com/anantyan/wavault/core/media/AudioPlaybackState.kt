package com.anantyan.wavault.core.media

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.abs

@Immutable
data class AudioPlaybackState(
    val activeMessageId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val speed: Float = 1.0f,
    val errorMessage: String? = null,
)

fun nextPlaybackSpeed(current: Float): Float = when {
    current < 1.25f -> 1.5f
    current < 1.75f -> 2.0f
    else -> 1.0f
}

fun formatPlaybackSpeedLabel(speed: Float): String = when {
    abs(speed - 1.5f) < 0.05f -> "1.5x"
    abs(speed - 2.0f) < 0.05f -> "2x"
    else -> "1x"
}

fun formatAudioDuration(durationMs: Long): String {
    val safeSeconds = durationMs.coerceAtLeast(0L) / 1000L
    val minutes = safeSeconds / 60L
    val seconds = safeSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
