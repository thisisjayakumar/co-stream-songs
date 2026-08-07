package com.syncplay.app.core.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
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
import kotlinx.coroutines.withContext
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

            override fun onPlayerError(error: PlaybackException) {
                Timber.e(error, "ExoPlayer playback error occurred: ${error.message}")
                updateState { it.copy(isPlaying = false) }
            }
        })

        // Poll position every 100ms on Main Thread for smooth UI updates & sync tracking
        scope.launch(Dispatchers.Main) {
            while (true) {
                try {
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
                } catch (e: Exception) {
                    Timber.w(e, "Error polling position")
                }
                delay(100)
            }
        }
    }

    fun prepareTrack(track: TrackEntity, playWhenReady: Boolean = false) {
        scope.launch(Dispatchers.Main) {
            try {
                currentTrackEntity = track
                val mediaMetadata = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .build()

                val mediaUri = Uri.parse(track.contentUri)
                val mediaItem = MediaItem.Builder()
                    .setUri(mediaUri)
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
                Timber.i("Prepared track successfully: '${track.title}' (URI: ${track.contentUri}, playWhenReady: $playWhenReady)")
            } catch (e: Exception) {
                Timber.e(e, "Failed to prepare track: '${track.title}' (URI: ${track.contentUri})")
                updateState { it.copy(isPlaying = false) }
            }
        }
    }

    fun play() {
        scope.launch(Dispatchers.Main) {
            try {
                val track = currentTrackEntity ?: playbackState.value.currentTrack
                if (exoPlayer.currentMediaItem == null && track != null) {
                    Timber.w("ExoPlayer media item missing upon play request. Re-preparing track: ${track.title}")
                    prepareTrack(track, playWhenReady = true)
                    return@launch
                }
                exoPlayer.play()
                Timber.i("ExoPlayer play() executed successfully on Main Thread")
            } catch (e: Exception) {
                Timber.e(e, "Error during ExoPlayer play()")
                updateState { it.copy(isPlaying = false) }
            }
        }
    }

    fun pause() {
        scope.launch(Dispatchers.Main) {
            try {
                exoPlayer.pause()
                Timber.i("ExoPlayer pause() executed successfully on Main Thread")
            } catch (e: Exception) {
                Timber.e(e, "Error during ExoPlayer pause()")
            }
        }
    }

    fun seekTo(positionMs: Long) {
        scope.launch(Dispatchers.Main) {
            try {
                exoPlayer.seekTo(positionMs)
                updateState { it.copy(positionMs = positionMs) }
                Timber.i("ExoPlayer seekTo($positionMs) executed successfully on Main Thread")
            } catch (e: Exception) {
                Timber.e(e, "Error seeking to $positionMs")
            }
        }
    }

    /**
     * Adjusts playback speed dynamically for micro-drift corrections (e.g. 0.98x - 1.02x)
     */
    fun setPlaybackSpeed(speed: Float) {
        scope.launch(Dispatchers.Main) {
            try {
                val clampedSpeed = speed.coerceIn(0.90f, 1.10f)
                if (exoPlayer.playbackParameters.speed != clampedSpeed) {
                    exoPlayer.playbackParameters = PlaybackParameters(clampedSpeed)
                    Timber.d("Adjusted ExoPlayer playback speed to: $clampedSpeed")
                }
            } catch (e: Exception) {
                Timber.e(e, "Error setting playback speed")
            }
        }
    }

    fun getCurrentPositionMs(): Long {
        return playbackState.value.positionMs
    }

    private inline fun updateState(transform: (PlaybackState) -> PlaybackState) {
        _playbackState.value = transform(_playbackState.value)
    }
}
