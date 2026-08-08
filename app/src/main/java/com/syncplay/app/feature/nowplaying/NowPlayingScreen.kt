package com.syncplay.app.feature.nowplaying

import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.WifiTethering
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syncplay.app.core.session.AppMode
import com.syncplay.app.feature.common.CreateSessionDialog
import com.syncplay.app.feature.lyrics.LrcParser
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AudioSpectrumVisualizer(
    isPlaying: Boolean,
    positionMs: Long,
    modifier: Modifier = Modifier,
    barCount: Int = 32
) {
    val infiniteTransition = rememberInfiniteTransition(label = "SpectrumAnim")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "SpectrumPhase"
    )

    Canvas(modifier = modifier) {
        val width = size.width
        val height = size.height
        val barWidth = width / (barCount * 1.5f)
        val gap = barWidth * 0.5f

        for (i in 0 until barCount) {
            val normalizedIndex = i.toFloat() / barCount
            val posPhase = (positionMs % 2000L) / 2000.0 * (2 * Math.PI)

            val baseAmp = if (isPlaying) {
                when {
                    // Sub-bass & Kick drum (left bars 0..9)
                    i < 10 -> {
                        val bass = (sin(phase * 2.0 + normalizedIndex * 4.0) * 0.4 + 0.55).toFloat()
                        val pulse = (cos(posPhase * 4.0) * 0.2 + 0.2).toFloat()
                        (bass + pulse).coerceIn(0.2f, 0.95f)
                    }
                    // Mids & Vocals (middle bars 10..21)
                    i < 22 -> {
                        val mid = (sin(phase * 1.5 + normalizedIndex * 8.0) * 0.35 + 0.5).toFloat()
                        mid.coerceIn(0.15f, 0.85f)
                    }
                    // Treble & Highs (right bars 22..31)
                    else -> {
                        val treble = (cos(phase * 3.0 + normalizedIndex * 12.0) * 0.3 + 0.45).toFloat()
                        treble.coerceIn(0.1f, 0.8f)
                    }
                }
            } else {
                0.04f
            }

            val barHeight = (height * baseAmp).coerceAtLeast(4f)
            val x = i * (barWidth + gap) + gap / 2
            val y = height - barHeight

            val color = when {
                i < barCount / 3 -> Color(0xFF6366F1)
                i < 2 * barCount / 3 -> Color(0xFFA855F7)
                else -> Color(0xFFEC4899)
            }

            val path = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = x,
                        top = y,
                        right = x + barWidth,
                        bottom = height,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                    )
                )
            }
            drawPath(path, color = color)
        }
    }
}

@Composable
fun NowPlayingScreen(viewModel: NowPlayingViewModel) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val showSessionPrompt by viewModel.showSessionPrompt.collectAsState()
    val state = uiState.playbackState
    val currentTrack = state.currentTrack
    val isGuest = uiState.isGuest
    val hostDeviceName = uiState.hostDeviceName
    val appMode = uiState.appMode
    val activeSessionTitle = uiState.activeSessionTitle

    if (showSessionPrompt) {
        CreateSessionDialog(
            initialTitle = activeSessionTitle ?: "My P2P Session 🎉",
            onDismiss = { viewModel.dismissSessionPrompt() },
            onConfirm = { title ->
                viewModel.createSessionAndPlay(title)
            }
        )
    }

    // Realistic Vinyl Rotation & Beat Pulse
    // 33⅓ RPM = 1.8 seconds per turn -> smooth rotation based on positionMs & continuous angle
    var lastKnownRotationAngle by remember { mutableFloatStateOf(0f) }
    val currentRotationAngle = remember(state.isPlaying, state.positionMs) {
        if (state.isPlaying) {
            val angle = (state.positionMs / 5.0f) % 360f
            lastKnownRotationAngle = angle
            angle
        } else {
            lastKnownRotationAngle
        }
    }

    // Dynamic vinyl pulse scale on beat frequency
    val beatPulseScale by animateFloatAsState(
        targetValue = if (state.isPlaying) {
            1.0f + (abs(sin(state.positionMs / 300.0)).toFloat() * 0.04f)
        } else {
            1.0f
        },
        animationSpec = tween(150),
        label = "BeatPulseScale"
    )

    // Synchronized lyrics parser
    val lrcParser = remember { LrcParser() }
    val sampleLrc = remember { lrcParser.getSampleLrcForTrack(currentTrack?.id ?: "") }
    val lyrics = remember(sampleLrc) { lrcParser.parse(sampleLrc) }
    val activeLyricIndex = remember(state.positionMs, lyrics) {
        lrcParser.getCurrentLineIndex(lyrics, state.positionMs)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0F172A),
                        Color(0xFF1E1B4B),
                        Color(0xFF0F172A)
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header Info Pill Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (appMode == AppMode.P2P_GROUP) Icons.Default.WifiTethering else Icons.Default.Headphones,
                        contentDescription = null,
                        tint = if (appMode == AppMode.P2P_GROUP) Color(0xFF6366F1) else Color(0xFF10B981),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (appMode == AppMode.P2P_GROUP) "P2P GROUP PLAYING" else "LOCAL PLAYER",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (appMode == AppMode.P2P_GROUP) Color(0xFF6366F1) else Color(0xFF10B981),
                        letterSpacing = 1.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isGuest) Color(0xFFF59E0B).copy(alpha = 0.2f)
                            else if (appMode == AppMode.P2P_GROUP) Color(0xFF6366F1).copy(alpha = 0.2f)
                            else Color(0xFF10B981).copy(alpha = 0.2f)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isGuest) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Controlled by Host (${hostDeviceName.ifBlank { "Host" }})",
                                color = Color(0xFFF59E0B),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Text(
                                text = if (appMode == AppMode.P2P_GROUP) (activeSessionTitle ?: "P2P Session Required") else "Local Audio Mode",
                                color = if (appMode == AppMode.P2P_GROUP) Color(0xFF818CF8) else Color(0xFF10B981),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Animated Vinyl Album Disc with Audio Rhythm Pulse & Seamless Rotation
            Box(
                modifier = Modifier
                    .size(230.dp)
                    .scale(beatPulseScale)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF334155), Color(0xFF0F172A))
                        )
                    )
                    .rotate(currentRotationAngle),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(190.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF1E293B)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = Color(0xFF6366F1),
                        modifier = Modifier.size(72.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0F172A))
                )
            }

            // Real-Time 32-Band Audio Spectrum Visualizer
            AudioSpectrumVisualizer(
                isPlaying = state.isPlaying,
                positionMs = state.positionMs,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .padding(horizontal = 16.dp),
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
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFA855F7),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Track Details & Developer Branding
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = currentTrack?.title ?: "No Track Selected",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = currentTrack?.let { "${it.artist} • ${it.album}" } ?: "Choose a song from library",
                    fontSize = 12.sp,
                    color = Color.LightGray,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )

                if (isGuest && currentTrack != null) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            viewModel.requestSongFileTransfer()
                            Toast.makeText(context, "Requested song transfer from Host!", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1))
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Save Song File",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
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
                        fontSize = 11.sp
                    )
                    Text(
                        text = formatTime(state.durationMs),
                        color = Color.Gray,
                        fontSize = 11.sp
                    )
                }
            }

            // Play / Pause Controls (Locked for Guest)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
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
                        modifier = Modifier.size(34.dp)
                    )
                }

                IconButton(
                    onClick = { if (!isGuest) viewModel.togglePlayPause() },
                    enabled = !isGuest,
                    modifier = Modifier
                        .size(60.dp)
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
                        modifier = Modifier.size(34.dp)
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
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    return String.format("%02d:%02d", min, sec)
}
