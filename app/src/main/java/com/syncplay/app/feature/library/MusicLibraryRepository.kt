package com.syncplay.app.feature.library

import android.content.ContentUris
import android.content.Context
import android.provider.MediaStore
import com.syncplay.app.core.database.TrackDao
import com.syncplay.app.core.database.TrackEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MusicLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val trackDao: TrackDao
) {
    val tracks: Flow<List<TrackEntity>> = trackDao.getAllTracks()

    suspend fun scanMediaStore() = withContext(Dispatchers.IO) {
        val foundTracks = mutableListOf<TrackEntity>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        try {
            val cursor = context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                "${MediaStore.Audio.Media.TITLE} ASC"
            )

            cursor?.use { c ->
                val idColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeColumn = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)

                while (c.moveToNext()) {
                    val id = c.getLong(idColumn)
                    val title = c.getString(titleColumn) ?: "Unknown Title"
                    val artist = c.getString(artistColumn) ?: "Unknown Artist"
                    val album = c.getString(albumColumn) ?: "Unknown Album"
                    val duration = c.getLong(durationColumn)
                    val size = c.getLong(sizeColumn)

                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    ).toString()

                    val trackHash = "hash_${id}_${size}"

                    foundTracks.add(
                        TrackEntity(
                            id = id.toString(),
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = duration,
                            contentUri = uri,
                            hash = trackHash,
                            fileSizeBytes = size
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Error scanning MediaStore")
        }

        // If no local tracks found, populate realistic demo tracks for testing
        if (foundTracks.isEmpty()) {
            Timber.i("No local media found. Seeding sample demo tracks.")
            foundTracks.addAll(getDemoTracks())
        }

        trackDao.insertTracks(foundTracks)
    }

    private fun getDemoTracks(): List<TrackEntity> {
        return listOf(
            TrackEntity(
                id = "demo_1",
                title = "Midnight Horizon (Demo)",
                artist = "SyncPlay Acoustic",
                album = "Acoustic Waves",
                durationMs = 214000L,
                contentUri = "https://storage.googleapis.com/exoplayer-test-media-0/play.mp3",
                hash = "demo_hash_1",
                fileSizeBytes = 3450000L
            ),
            TrackEntity(
                id = "demo_2",
                title = "Neon Pulse (Demo)",
                artist = "ElectroSync",
                album = "Synthwave Beats",
                durationMs = 185000L,
                contentUri = "https://storage.googleapis.com/exoplayer-test-media-0/Jazz_In_Paris.mp3",
                hash = "demo_hash_2",
                fileSizeBytes = 2980000L
            ),
            TrackEntity(
                id = "demo_3",
                title = "Starlight Symphony (Demo)",
                artist = "Harmonic Drift",
                album = "Chilled Vibrations",
                durationMs = 240000L,
                contentUri = "https://storage.googleapis.com/exoplayer-test-media-1/m4a/synth.m4a",
                hash = "demo_hash_3",
                fileSizeBytes = 4120000L
            )
        )
    }
}
