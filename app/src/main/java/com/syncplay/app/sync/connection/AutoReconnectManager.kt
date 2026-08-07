package com.syncplay.app.sync.connection

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

enum class ReconnectStatus {
    IDLE,
    RECONNECTING,
    RECONNECTED,
    FAILED
}

@Singleton
class AutoReconnectManager @Inject constructor() {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    private val _reconnectStatus = MutableStateFlow(ReconnectStatus.IDLE)
    val reconnectStatus: StateFlow<ReconnectStatus> = _reconnectStatus.asStateFlow()

    private var reconnectJob: Job? = null
    private var lastTargetIp: String? = null

    fun triggerAutoReconnect(targetIp: String, reconnectAction: suspend (String) -> Boolean) {
        lastTargetIp = targetIp
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            _reconnectStatus.value = ReconnectStatus.RECONNECTING
            val backoffMs = listOf(1000L, 2000L, 4000L, 8000L, 15000L)

            for ((attempt, delayMs) in backoffMs.withIndex()) {
                Timber.i("Auto-reconnect attempt #${attempt + 1} to $targetIp in ${delayMs}ms...")
                delay(delayMs)
                val success = try {
                    reconnectAction(targetIp)
                } catch (e: Exception) {
                    false
                }

                if (success) {
                    Timber.i("Auto-reconnect succeeded on attempt #${attempt + 1}")
                    _reconnectStatus.value = ReconnectStatus.RECONNECTED
                    return@launch
                }
            }
            Timber.e("Auto-reconnect exhausted all attempts")
            _reconnectStatus.value = ReconnectStatus.FAILED
        }
    }

    fun reset() {
        reconnectJob?.cancel()
        reconnectJob = null
        _reconnectStatus.value = ReconnectStatus.IDLE
    }
}
