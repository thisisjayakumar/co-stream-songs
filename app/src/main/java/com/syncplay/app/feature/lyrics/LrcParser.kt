package com.syncplay.app.feature.lyrics

import timber.log.Timber

data class LrcLine(
    val timestampMs: Long,
    val text: String
)

class LrcParser {

    /**
     * Parses standard LRC formatted text string into timestamped LrcLine objects.
     * Example input: [00:12.50] Verse 1: Starlight horizon
     */
    fun parse(lrcContent: String): List<LrcLine> {
        val lines = mutableListOf<LrcLine>()
        val regex = Regex("""\[(\d{2}):(\d{2})\.(\d{2,3})\](.*)""")

        try {
            lrcContent.lines().forEach { line ->
                val match = regex.find(line.trim())
                if (match != null) {
                    val minutes = match.groupValues[1].toLongOrNull() ?: 0L
                    val seconds = match.groupValues[2].toLongOrNull() ?: 0L
                    val millisStr = match.groupValues[3]
                    val millis = if (millisStr.length == 2) millisStr.toLong() * 10 else millisStr.toLong()
                    val text = match.groupValues[4].trim()

                    val timestampMs = (minutes * 60 * 1000) + (seconds * 1000) + millis
                    if (text.isNotEmpty()) {
                        lines.add(LrcLine(timestampMs, text))
                    }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error parsing LRC content")
        }

        return lines.sortedBy { it.timestampMs }
    }

    fun getSampleLrcForTrack(trackId: String): String {
        return """
            [00:02.00] ♪ SyncPlay Synchronized Playback ♪
            [00:08.00] Underneath the midnight sky
            [00:14.50] We share the harmony in rhythm and time
            [00:21.00] Two devices playing as one single mind
            [00:28.50] Feel the bass line align across the wire
            [00:36.00] Near-perfect sync, sound rising higher
            [00:44.00] ♪ Instrumental Spectrum Bridge ♪
            [00:55.00] SyncPlay keeps us connected wherever we go
        """.trimIndent()
    }

    /**
     * Binary search to find the active lyric line index for current playback position
     */
    fun getCurrentLineIndex(lyrics: List<LrcLine>, currentPositionMs: Long): Int {
        if (lyrics.isEmpty()) return -1
        var low = 0
        var high = lyrics.size - 1
        var result = -1

        while (low <= high) {
            val mid = (low + high) / 2
            if (lyrics[mid].timestampMs <= currentPositionMs) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }
}
