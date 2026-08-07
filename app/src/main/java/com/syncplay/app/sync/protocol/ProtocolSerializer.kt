package com.syncplay.app.sync.protocol

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ProtocolSerializer @Inject constructor() {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(message: SyncMessage): String {
        return json.encodeToString(message)
    }

    fun decode(jsonString: String): SyncMessage? {
        return try {
            json.decodeFromString<SyncMessage>(jsonString)
        } catch (e: Exception) {
            Timber.e(e, "Failed to decode SyncMessage: $jsonString")
            null
        }
    }
}
