package com.anantyan.wavault.core.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioPlayerController @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    private var player: ExoPlayer? = null
    private var positionPollJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val exo = player ?: return
            val duration = exo.duration.takeIf { it > 0L } ?: _state.value.durationMs
            _state.value = _state.value.copy(
                isPlaying = isPlaying,
                durationMs = duration,
                positionMs = exo.currentPosition.coerceAtLeast(0L),
            )
            if (isPlaying) {
                startPollingPosition()
            } else {
                stopPollingPosition()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val exo = player ?: return
            when (playbackState) {
                Player.STATE_READY -> {
                    val duration = exo.duration.takeIf { it > 0L } ?: _state.value.durationMs
                    _state.value = _state.value.copy(durationMs = duration)
                }

                Player.STATE_ENDED -> {
                    stopPollingPosition()
                    exo.seekTo(0L)
                    exo.pause()
                    _state.value = AudioPlaybackState(speed = _state.value.speed)
                }

                else -> Unit
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopPollingPosition()
            player?.stop()
            player?.clearMediaItems()
            _state.value = AudioPlaybackState(
                activeMessageId = _state.value.activeMessageId,
                isPlaying = false,
                speed = _state.value.speed,
                errorMessage = error.localizedMessage ?: "Audio playback failed.",
            )
        }
    }

    fun playOrToggle(messageId: Long, file: File) {
        mainScope.launch {
            if (!file.exists() || !file.isFile) {
                stopInternal()
                _state.value = _state.value.copy(
                    activeMessageId = messageId,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    errorMessage = "Audio file missing.",
                )
                return@launch
            }

            val exo = ensurePlayer()
            val isSameActive = _state.value.activeMessageId == messageId &&
                exo.playbackState != Player.STATE_IDLE &&
                exo.playbackState != Player.STATE_ENDED

            if (isSameActive) {
                if (exo.isPlaying) {
                    exo.pause()
                } else {
                    exo.play()
                }
            } else {
                stopPollingPosition()
                _state.value = _state.value.copy(
                    activeMessageId = messageId,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    errorMessage = null,
                )
                exo.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                exo.playbackParameters = PlaybackParameters(_state.value.speed)
                exo.prepare()
                exo.play()
            }
        }
    }

    fun seekTo(messageId: Long, positionMs: Long) {
        mainScope.launch {
            val exo = player ?: return@launch
            if (_state.value.activeMessageId != messageId) return@launch
            val clamped = positionMs.coerceAtLeast(0L)
            exo.seekTo(clamped)
            _state.value = _state.value.copy(positionMs = clamped)
        }
    }

    fun cycleSpeed() {
        mainScope.launch {
            val nextSpeed = nextPlaybackSpeed(_state.value.speed)
            _state.value = _state.value.copy(speed = nextSpeed)
            player?.playbackParameters = PlaybackParameters(nextSpeed)
        }
    }

    fun stop() {
        mainScope.launch {
            stopInternal()
        }
    }

    private fun stopInternal() {
        stopPollingPosition()
        player?.stop()
        player?.clearMediaItems()
        _state.value = AudioPlaybackState(speed = _state.value.speed)
    }

    private fun ensurePlayer(): ExoPlayer {
        val existing = player
        if (existing != null) return existing
        return ExoPlayer.Builder(context)
            .build()
            .also { created ->
                created.addListener(listener)
                player = created
            }
    }

    private fun startPollingPosition() {
        if (positionPollJob?.isActive == true) return
        positionPollJob = mainScope.launch {
            while (isActive) {
                val exo = player ?: break
                if (!exo.isPlaying) break
                val duration = exo.duration.takeIf { it > 0L } ?: _state.value.durationMs
                _state.value = _state.value.copy(
                    positionMs = exo.currentPosition.coerceAtLeast(0L),
                    durationMs = duration,
                )
                delay(POSITION_POLL_INTERVAL_MS)
            }
        }
    }

    private fun stopPollingPosition() {
        positionPollJob?.cancel()
        positionPollJob = null
    }

    companion object {
        private const val POSITION_POLL_INTERVAL_MS = 200L
    }
}
