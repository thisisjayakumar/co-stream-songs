package com.syncplay.app.core.connection

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DeviceNameManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _deviceName = MutableStateFlow(getSavedOrSystemDeviceName())
    val deviceName: StateFlow<String> = _deviceName.asStateFlow()

    companion object {
        private const val PREFS_NAME = "syncplay_device_prefs"
        private const val KEY_CUSTOM_DEVICE_NAME = "key_custom_device_name"

        fun getDefaultSystemDeviceName(): String {
            val rawMan = Build.MANUFACTURER
            val rawMod = Build.MODEL
            if (rawMan.isNullOrBlank() || rawMod.isNullOrBlank()) {
                return "Android Device"
            }
            val manufacturer = rawMan.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            val model = rawMod
            return if (model.startsWith(manufacturer, ignoreCase = true)) {
                model.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            } else {
                "$manufacturer $model"
            }
        }
    }

    private fun getSavedOrSystemDeviceName(): String {
        val saved = prefs.getString(KEY_CUSTOM_DEVICE_NAME, null)
        return if (saved != null && saved.isNotBlank()) {
            saved
        } else {
            getDefaultSystemDeviceName()
        }
    }

    fun setDeviceName(newName: String) {
        val trimmed = newName.trim().ifBlank { getDefaultSystemDeviceName() }
        prefs.edit().putString(KEY_CUSTOM_DEVICE_NAME, trimmed).apply()
        _deviceName.value = trimmed
        Timber.i("Device name updated to: '$trimmed'")
    }

    fun getDeviceName(): String {
        return _deviceName.value
    }
}
