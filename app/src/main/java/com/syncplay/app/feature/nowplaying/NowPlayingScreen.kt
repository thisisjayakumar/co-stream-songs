package com.syncplay.app.feature.nowplaying

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncplay.app.feature.lyrics.LrcParser
import com.syncplay.app.feature.visualizer.AudioSpectrumBars

fun formatTime(ms: Long): String {
    val totalSeconds = (ms / 1000).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return String.format("%d:%02d", minutes, seconds)
}

@Composable
fun NowPlayingScreen(viewModel: NowPlayingViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val state = uiState.playbackState
    val currentTrack = state.currentTrack
    val isGuest = uiState.isGuest

    val lrcParser = remember { LrcParser() }
    val lyrics = remember(currentTrack?.id) {
        val sampleLrc = lrcParser.getSampleLrcForTrack(currentTrack?.id ?: "")
        lrcParser.parse(sampleLrc)
    }
    val activeLyricIndex = remember(lyrics, state.positionMs) {
        lrcParser.getCurrentLineIndex(lyrics, state.positionMs)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "Vinyl")
    val rotationAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 8000, easing = LinearEasing)
        ),
        label = "Rotation"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F172A),
                        Color(0xFF31103F),
                        Color(0xFF0F172A)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header / Sync Gauge & Lock Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "NOW PLAYING",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.LightGray,
                    letterSpacing = 2.sp
                )

                // Sync status indicator pill
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            kotlin.math.abs(uiState.driftMs) <= 30 -> Color(0xFF059669)
                            kotlin.math.abs(uiState.driftMs) <= 250 -> Color(0xFFD97706)
                            else -> Color(0xFFDC2626)
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Sync: ${uiState.driftMs}ms",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (isGuest) {
                Card(
                    modifier = Modifier.padding(vertical = 4.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFD97706).copy(alpha = 0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Controlled by Host (${uiState.hostDeviceName.ifBlank { "Host" }})",
                            color = Color(0xFFFBBF24),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Animated Vinyl Album Art
            Box(
                modifier = Modifier
                    .size(180.dp)
                    .clip(CircleShape)
                    .rotate(if (state.isPlaying) rotationAngle else 0f)
                    .background(
                        Brush.sweepGradient(
                            colors = listOf(
                                Color(0xFF1E1B4B),
                                Color(0xFF6366F1),
                                Color(0xFFA855F7),
                                Color(0xFF1E1B4B)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFF6366F1),
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            // 32-Band Audio Spectrum Visualizer
            AudioSpectrumBars(
                isPlaying = state.isPlaying,
                positionMs = state.positionMs,
                modifier = Modifier.fillMaxWidth().height(45.dp),
                barCount = 32
            )

            // Synchronized Lyric Display Line
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B).copy(alpha = 0.7f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val lyricText = if (activeLyricIndex in lyrics.indices) {
                        lyrics[activeLyricIndex].text
                    } else {
                        "♪ Synced Playback Ready ♪"
                    }

                    Text(
                        text = lyricText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFA855F7),
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Track Details & Developer Branding
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = currentTrack?.title ?: "No Track Selected",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = currentTrack?.let { "${it.artist} • ${it.album}" } ?: "Choose a song from library",
                    fontSize = 13.sp,
                    color = Color.LightGray,
                    textAlign = TextAlign.Center
                )

                if (isGuest && currentTrack != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            viewModel.requestSongFileTransfer()
                            Toast.makeText(context, "Requested song transfer from Host!", Toast.LENGTH_SHORT).show()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Song File", fontSize = 12.sp)
                    }
                }
            }

            // Playback Slider & Timers
            Column(modifier = Modifier.fillMaxWidth()) {
                val maxDuration = state.durationMs.coerceAtLeast(1L)
                val clampedPosition = state.positionMs.coerceIn(0L, maxDuration)
                Slider(
                    value = clampedPosition.toFloat(),
                    onValueChange = { if (!isGuest) viewModel.seekTo(it.toLong()) },
                    enabled = !isGuest,
                    valueRange = 0f..maxDuration.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = if (isGuest) Color.Gray else Color(0xFF6366F1),
                        activeTrackColor = Color(0xFF6366F1),
                        inactiveTrackColor = Color(0xFF334155)
                    )
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatTime(state.positionMs),
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                    Text(
                        text = formatTime(state.durationMs),
                        color = Color.Gray,
                        fontSize = 12.sp
                    )
                }
            }

            // Play / Pause Controls (Locked for Guest)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (!isGuest) viewModel.playPreviousTrack() },
                    enabled = !isGuest
                ) {
                    Icon(
                        Icons.Default.SkipPrevious,
                        contentDescription = "Previous Track",
                        tint = if (isGuest) Color.DarkGray else Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = { if (!isGuest) viewModel.togglePlayPause() },
                    enabled = !isGuest,
                    modifier = Modifier
                        .size(64.dp)
                        .background(
                            if (isGuest) Brush.linearGradient(listOf(Color.DarkGray, Color.Gray))
                            else Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFFA855F7))),
                            shape = CircleShape
                        )
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play/Pause",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }

                IconButton(
                    onClick = { if (!isGuest) viewModel.playNextTrack() },
                    enabled = !isGuest
                ) {
                    Icon(
                        Icons.Default.SkipNext,
                        contentDescription = "Next Track",
                        tint = if (isGuest) Color.DarkGray else Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}
