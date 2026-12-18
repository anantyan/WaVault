package com.anantyan.wavault.core.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class AudioPlaybackStateTest {

    @Test
    fun nextPlaybackSpeed_cyclesThroughSupportedRates() {
        assertEquals(1.5f, nextPlaybackSpeed(1.0f), 0.01f)
        assertEquals(2.0f, nextPlaybackSpeed(1.5f), 0.01f)
        assertEquals(1.0f, nextPlaybackSpeed(2.0f), 0.01f)
        assertEquals("1x", formatPlaybackSpeedLabel(1.0f))
        assertEquals("1.5x", formatPlaybackSpeedLabel(1.5f))
        assertEquals("2x", formatPlaybackSpeedLabel(2.0f))
    }

    @Test
    fun formatAudioDuration_formatsMinutesAndSecondsCorrectly() {
        assertEquals("00:00", formatAudioDuration(-500L))
        assertEquals("00:00", formatAudioDuration(0L))
        assertEquals("00:09", formatAudioDuration(9_400L))
        assertEquals("01:05", formatAudioDuration(65_000L))
        assertEquals("12:34", formatAudioDuration(754_000L))
    }

    @Test
    fun audioPlaybackState_defaultsAreClean() {
        val state = AudioPlaybackState()
        assertNull(state.activeMessageId)
        assertFalse(state.isPlaying)
        assertEquals(0L, state.positionMs)
        assertEquals(0L, state.durationMs)
        assertEquals(1.0f, state.speed, 0.01f)
        assertNull(state.errorMessage)
    }
}
