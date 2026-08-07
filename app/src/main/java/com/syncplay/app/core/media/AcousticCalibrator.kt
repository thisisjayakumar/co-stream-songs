package com.syncplay.app.core.media

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sin

sealed class CalibrationStatus {
    object Idle : CalibrationStatus()
    object EmittingPulse : CalibrationStatus()
    object ListeningForEcho : CalibrationStatus()
    data class Success(val measuredLatencyMs: Long) : CalibrationStatus()
    data class Error(val message: String) : CalibrationStatus()
}

@Singleton
class AcousticCalibrator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val btLatencyManager: BtLatencyManager
) {
    private val _calibrationStatus = MutableStateFlow<CalibrationStatus>(CalibrationStatus.Idle)
    val calibrationStatus: StateFlow<CalibrationStatus> = _calibrationStatus.asStateFlow()

    private val SAMPLE_RATE = 44100
    private val PULSE_DURATION_MS = 50
    private val PULSE_FREQ_HZ = 1000.0

    @SuppressLint("MissingPermission")
    suspend fun runAcousticCalibration(): Long = withContext(Dispatchers.IO) {
        _calibrationStatus.value = CalibrationStatus.EmittingPulse

        val bufferSize = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        var audioRecord: AudioRecord? = null
        try {
            audioRecord = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize * 2
            )

            val pcmData = generateSineWavePcm(PULSE_FREQ_HZ, PULSE_DURATION_MS, SAMPLE_RATE)

            val audioTrack = AudioTrack.Builder()
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(pcmData.size)
                .build()

            audioRecord.startRecording()
            _calibrationStatus.value = CalibrationStatus.ListeningForEcho

            val startTimeNs = System.nanoTime()
            audioTrack.write(pcmData, 0, pcmData.size)
            audioTrack.play()

            val recordBuffer = ShortArray(bufferSize)
            var peakDetectedTimeNs = 0L
            val thresholdAmplitude = 8000 // Threshold for detecting pulse echo

            val deadlineMs = System.currentTimeMillis() + 1500 // 1.5s timeout
            while (System.currentTimeMillis() < deadlineMs) {
                val readShorts = audioRecord.read(recordBuffer, 0, recordBuffer.size)
                if (readShorts > 0) {
                    for (i in 0 until readShorts) {
                        val sample = recordBuffer[i]
                        if (Math.abs(sample.toInt()) > thresholdAmplitude) {
                            peakDetectedTimeNs = System.nanoTime()
                            break
                        }
                    }
                }
                if (peakDetectedTimeNs > 0L) break
            }

            audioTrack.stop()
            audioTrack.release()

            if (peakDetectedTimeNs > 0L) {
                val measuredLatencyMs = ((peakDetectedTimeNs - startTimeNs) / 1_000_000L).coerceIn(0L, 800L)
                Timber.i("Acoustic calibration detected BT latency: ${measuredLatencyMs}ms")
                btLatencyManager.setManualLatencyOffsetMs(measuredLatencyMs)
                _calibrationStatus.value = CalibrationStatus.Success(measuredLatencyMs)
                return@withContext measuredLatencyMs
            } else {
                Timber.w("Acoustic calibration timed out: Echo peak not detected")
                _calibrationStatus.value = CalibrationStatus.Error("Peak echo not detected. Check mic volume.")
                return@withContext 0L
            }
        } catch (e: Exception) {
            Timber.e(e, "Error during acoustic calibration")
            _calibrationStatus.value = CalibrationStatus.Error(e.message ?: "Calibration error")
            return@withContext 0L
        } finally {
            try { audioRecord?.stop(); audioRecord?.release() } catch (e: Exception) {}
        }
    }

    private fun generateSineWavePcm(freqHz: Double, durationMs: Int, sampleRate: Int): ByteArray {
        val count = (sampleRate * (durationMs / 1000.0)).toInt()
        val pcm = ByteArray(count * 2)
        for (i in 0 until count) {
            val angle = 2.0 * Math.PI * i / (sampleRate / freqHz)
            val sample = (sin(angle) * 32767).toInt().toShort()
            pcm[i * 2] = (sample.toInt() and 0x00FF).toByte()
            pcm[i * 2 + 1] = ((sample.toInt() and 0xFF00) shr 8).toByte()
        }
        return pcm
    }

    fun resetStatus() {
        _calibrationStatus.value = CalibrationStatus.Idle
    }
}
