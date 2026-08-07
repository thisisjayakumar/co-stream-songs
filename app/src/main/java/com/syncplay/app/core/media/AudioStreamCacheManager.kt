package com.syncplay.app.core.media

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AudioStreamCacheManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val cacheDir = File(context.cacheDir, "stream_cache")

    init {
        if (!cacheDir.exists()) {
            cacheDir.mkdirs()
        }
    }

    fun getCacheDir(): File {
        if (!cacheDir.exists()) cacheDir.mkdirs()
        return cacheDir
    }

    fun getCacheSizeBytes(): Long {
        if (!cacheDir.exists()) return 0L
        return cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearCache(): Long {
        val sizeBefore = getCacheSizeBytes()
        try {
            if (cacheDir.exists()) {
                cacheDir.deleteRecursively()
                cacheDir.mkdirs()
            }
            Timber.i("Stream audio cache cleared ($sizeBefore bytes freed)")
        } catch (e: Exception) {
            Timber.e(e, "Error clearing stream audio cache")
        }
        return sizeBefore
    }
}
