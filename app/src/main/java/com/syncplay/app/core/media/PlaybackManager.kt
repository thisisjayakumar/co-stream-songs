package com.syncplay.app.core.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.ExoPlayer
import com.syncplay.app.core.database.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaybackManager @Inject constructor(
    @ApplicationContext private val context: Context,
    val exoPlayer: ExoPlayer
) {
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val _playbackState = MutableStateFlow(PlaybackState())
    val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

    private var currentTrackEntity: TrackEntity? = null

    init {
        exoPlayer.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                updateState { it.copy(isPlaying = isPlaying) }
            }

            override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
                updateState { it.copy(playbackSpeed = playbackParameters.speed) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    updateState { it.copy(isPlaying = false, positionMs = 0) }
                }
            }
        })

        // Poll position every 100ms for smooth UI updates & sync tracking
        scope.launch {
            while (true) {
                if (exoPlayer.isPlaying) {
                    val pos = exoPlayer.currentPosition
                    val dur = exoPlayer.duration.coerceAtLeast(0L)
                    val buf = exoPlayer.bufferedPosition
                    updateState {
                        it.copy(
                            positionMs = pos,
                            durationMs = dur,
                            bufferedPositionMs = buf
                        )
                    }
                }
                delay(100)
            }
        }
    }

    fun prepareTrack(track: TrackEntity, playWhenReady: Boolean = false) {
        currentTrackEntity = track
        val mediaMetadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(track.contentUri))
            .setMediaId(track.id)
            .setMediaMetadata(mediaMetadata)
            .build()

        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = playWhenReady

        updateState {
            it.copy(
                currentTrack = track,
                durationMs = track.durationMs,
                positionMs = 0L
            )
        }
        Timber.i("Prepared track: ${track.title} (playWhenReady=$playWhenReady)")
    }

    fun play() {
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun seekTo(positionMs: Long) {
        exoPlayer.seekTo(positionMs)
        updateState { it.copy(positionMs = positionMs) }
    }

    /**
     * Adjusts playback speed dynamically for micro-drift corrections (e.g. 0.98x - 1.02x)
     */
    fun setPlaybackSpeed(speed: Float) {
        val clampedSpeed = speed.coerceIn(0.90f, 1.10f)
        if (exoPlayer.playbackParameters.speed != clampedSpeed) {
            exoPlayer.playbackParameters = PlaybackParameters(clampedSpeed)
            Timber.d("Adjusted ExoPlayer playback speed to: $clampedSpeed")
        }
    }

    fun getCurrentPositionMs(): Long {
        return exoPlayer.currentPosition
    }

    private inline fun updateState(transform: (PlaybackState) -> PlaybackState) {
        _playbackState.value = transform(_playbackState.value)
    }
}
