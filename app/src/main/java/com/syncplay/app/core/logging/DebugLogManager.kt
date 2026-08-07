package com.syncplay.app.core.logging

import android.content.Context
import android.content.SharedPreferences
import com.syncplay.app.core.logging.FileLoggingTree
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DebugLogManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isDebugLoggingEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_DEBUG_LOGGING, true) // Enabled by default so crashes are caught
    )
    val isDebugLoggingEnabled: StateFlow<Boolean> = _isDebugLoggingEnabled.asStateFlow()

    private var fileLoggingTree: FileLoggingTree? = null

    companion object {
        private const val PREFS_NAME = "syncplay_debug_prefs"
        private const val KEY_DEBUG_LOGGING = "key_debug_logging_enabled"
        private const val LOG_FILE_NAME = "syncplay_debug.log"

        fun getLogFile(context: Context): File {
            val logDir = File(context.filesDir, "logs")
            if (!logDir.exists()) {
                logDir.mkdirs()
            }
            return File(logDir, LOG_FILE_NAME)
        }
    }

    init {
        val logFile = getLogFile(context)
        fileLoggingTree = FileLoggingTree(logFile, _isDebugLoggingEnabled.value)
        fileLoggingTree?.let { Timber.plant(it) }

        // Setup uncaught crash handler to log uncaught app crashes
        setupCrashHandler(logFile)
    }

    fun setDebugLoggingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEBUG_LOGGING, enabled).apply()
        _isDebugLoggingEnabled.value = enabled
        fileLoggingTree?.setLoggingEnabled(enabled)
        Timber.i("Debug file logging state changed to: $enabled")
    }

    fun getLogContent(): String {
        val logFile = getLogFile(context)
        return if (logFile.exists()) {
            try {
                logFile.readText()
            } catch (e: Exception) {
                "Error reading log file: ${e.localizedMessage}"
            }
        } else {
            "No log file found."
        }
    }

    fun getLogFileSizeFormatted(): String {
        val logFile = getLogFile(context)
        if (!logFile.exists()) return "0 KB"
        val bytes = logFile.length()
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            else -> String.format("%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun clearLogFile() {
        val logFile = getLogFile(context)
        try {
            if (logFile.exists()) {
                logFile.writeText("")
            }
            Timber.i("Debug log file cleared by user")
        } catch (e: Exception) {
            Timber.e(e, "Failed to clear log file")
        }
    }

    private fun setupCrashHandler(logFile: File) {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val timestamp = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", java.util.Locale.US).format(java.util.Date())
                val stackTrace = android.util.Log.getStackTraceString(throwable)
                val crashMessage = "\n================ FATAL UNCAUGHT CRASH ================\n" +
                        "Timestamp: $timestamp\n" +
                        "Thread: ${thread.name} (id=${thread.id})\n" +
                        "Exception: ${throwable.javaClass.name}: ${throwable.message}\n" +
                        "Stacktrace:\n$stackTrace\n" +
                        "======================================================\n"
                
                logFile.appendText(crashMessage)
            } catch (e: Exception) {
                android.util.Log.e("DebugLogManager", "Failed to log crash to file", e)
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
