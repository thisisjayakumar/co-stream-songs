package com.syncplay.app.core.logging

import android.util.Log
import timber.log.Timber
import java.io.File
import java.io.FileWriter
import java.io.PrintWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class FileLoggingTree(
    private val logFile: File,
    @Volatile private var isEnabled: Boolean
) : Timber.Tree() {

    private val executor = Executors.newSingleThreadExecutor()
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    fun setLoggingEnabled(enabled: Boolean) {
        this.isEnabled = enabled
    }

    override fun log(priority: Int, tag: String?, message: String, t: Throwable?) {
        if (!isEnabled) return

        val priorityStr = when (priority) {
            Log.VERBOSE -> "VERBOSE"
            Log.DEBUG -> "DEBUG"
            Log.INFO -> "INFO"
            Log.WARN -> "WARN"
            Log.ERROR -> "ERROR"
            Log.ASSERT -> "ASSERT"
            else -> "LOG"
        }

        val timestamp = dateFormat.format(Date())
        val threadName = Thread.currentThread().name
        val tagStr = tag ?: "SyncPlay"

        val formattedMessage = StringBuilder()
            .append("[$timestamp] [$priorityStr] [$threadName] [$tagStr]: ")
            .append(message)

        if (t != null) {
            formattedMessage.append("\n").append(Log.getStackTraceString(t))
        }
        formattedMessage.append("\n")

        val logText = formattedMessage.toString()

        executor.execute {
            try {
                FileWriter(logFile, true).use { writer ->
                    writer.write(logText)
                }
            } catch (e: Exception) {
                Log.e("FileLoggingTree", "Failed to write log to file: ${e.localizedMessage}")
            }
        }
    }
}
