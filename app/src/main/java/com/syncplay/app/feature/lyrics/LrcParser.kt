package com.syncplay.app.feature.lyrics

import timber.log.Timber

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

class LrcParser {

    fun parse(lrcContent: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        val regex = Regex("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})\\](.*)")

        lrcContent.lines().forEach { rawLine ->
            val match = regex.find(rawLine.trim())
            if (match != null) {
                val (minStr, secStr, msStr, text) = match.destructured
                val minutes = minStr.toLongOrNull() ?: 0L
                val seconds = secStr.toLongOrNull() ?: 0L
                val ms = if (msStr.length == 2) msStr.toLong() * 10 else msStr.toLong()
                val totalMs = (minutes * 60 * 1000) + (seconds * 1000) + ms

                lines.add(LyricLine(totalMs, text.trim()))
            }
        }
        return lines.sortedBy { it.timestampMs }
    }

    fun getCurrentLineIndex(lyrics: List<LyricLine>, currentPositionMs: Long): Int {
        if (lyrics.isEmpty()) return -1
        for (i in lyrics.indices.reversed()) {
            if (currentPositionMs >= lyrics[i].timestampMs) {
                return i
            }
        }
        return 0
    }

    fun getSampleLrcForTrack(trackId: String): String {
        return """
            [00:02.00] ♪ SyncPlay Cross-Device Synchronized Audio ♪
            [00:06.50] Two devices playing as one
            [00:11.00] Monotonic clock ticks in harmony
            [00:16.00] Near-zero drift across Bluetooth air
            [00:22.00] Feel the rhythm aligned in time
            [00:28.00] Crystal clear acoustics without the cloud
            [00:35.00] SyncPlay — Music Shared Perfectly
        """.trimIndent()
    }
}
