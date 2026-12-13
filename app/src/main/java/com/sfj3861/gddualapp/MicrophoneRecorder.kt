package com.sfj3861.gddualapp

import android.content.Context
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import java.io.File

/**
 * Records the microphone to its own MPEG-4/AAC file.
 *
 * NoiseSuppressor and AcousticEchoCanceler are optional platform effects:
 * availability and effectiveness depend on the Android device/audio route.
 */
class MicrophoneRecorder(
    private val context: Context,
    private val outputFile: File
) {
    private var recorder: MediaRecorder? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var echoCanceler: AcousticEchoCanceler? = null

    fun start() {
        check(recorder == null) { "El micrófono ya está grabando" }

        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        try {
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioSamplingRate(44_100)
            mediaRecorder.setAudioEncodingBitRate(128_000)
            mediaRecorder.setOutputFile(outputFile.absolutePath)
            mediaRecorder.prepare()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val sessionId = mediaRecorder.audioSessionId
                if (sessionId != 0) {
                    if (NoiseSuppressor.isAvailable()) {
                        try {
                            noiseSuppressor = NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                        } catch (error: Exception) {
                            Log.w(TAG, "NoiseSuppressor no disponible para esta sesión", error)
                        }
                    }
                    if (AcousticEchoCanceler.isAvailable()) {
                        try {
                            echoCanceler = AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                        } catch (error: Exception) {
                            Log.w(TAG, "AcousticEchoCanceler no disponible para esta sesión", error)
                        }
                    }
                }
            }

            mediaRecorder.start()
            recorder = mediaRecorder
        } catch (error: Exception) {
            releaseEffects()
            try {
                mediaRecorder.reset()
                mediaRecorder.release()
            } catch (_: Exception) {
            }
            outputFile.delete()
            throw error
        }
    }

    fun stop() {
        val activeRecorder = recorder ?: return
        recorder = null
        try {
            activeRecorder.stop()
        } catch (error: RuntimeException) {
            Log.w(TAG, "Grabación de micrófono demasiado corta o inválida", error)
            outputFile.delete()
        } finally {
            try {
                activeRecorder.reset()
                activeRecorder.release()
            } catch (_: Exception) {
            }
            releaseEffects()
        }
    }

    private fun releaseEffects() {
        try {
            noiseSuppressor?.enabled = false
            noiseSuppressor?.release()
        } catch (_: Exception) {
        }
        noiseSuppressor = null

        try {
            echoCanceler?.enabled = false
            echoCanceler?.release()
        } catch (_: Exception) {
        }
        echoCanceler = null
    }

    companion object {
        private const val TAG = "GDDualMicrophone"
    }
}
