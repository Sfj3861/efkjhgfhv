package com.sfj3861.gddualapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.audio.MicrophoneSource
import com.pedro.encoder.input.sources.video.NoVideoSource
import com.pedro.encoder.input.sources.video.ScreenSource
import com.pedro.library.generic.GenericStream

class LiveStreamService : Service(), ConnectChecker {
    private var stream: GenericStream? = null
    private var projection: MediaProjection? = null
    private val handler = Handler(Looper.getMainLooper())
    private var stopRunnable: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        stream = GenericStream(this, this, NoVideoSource(), MicrophoneSource()).apply {
            getGlInterface().setForceRender(true, 60)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopStreaming()
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) return START_NOT_STICKY

        val notification = buildNotification("Preparando retransmisión…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(NOTIFICATION_ID, notification, types)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        try {
            val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
            val resultData = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
                ?: throw IllegalArgumentException("Falta el permiso de captura de pantalla")
            val url = intent.getStringExtra(EXTRA_URL).orEmpty()
            require(url.startsWith("rtmp://") || url.startsWith("rtmps://")) {
                "La dirección debe comenzar por rtmp:// o rtmps://"
            }
            val width = intent.getIntExtra(EXTRA_WIDTH, 1920)
            val height = intent.getIntExtra(EXTRA_HEIGHT, 1080)
            val fps = intent.getIntExtra(EXTRA_FPS, 60)
            val bitrate = intent.getIntExtra(EXTRA_BITRATE, 8_000_000)
            val delayMs = intent.getLongExtra(EXTRA_DELAY_MS, 0L)
            val durationMs = intent.getLongExtra(EXTRA_DURATION_MS, 0L)

            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("Android no concedió la captura")
            val current = stream ?: throw IllegalStateException("Motor de streaming no inicializado")
            check(current.prepareVideo(width, height, bitrate, rotation = 0)) {
                "No se pudo preparar el codificador de vídeo"
            }
            check(current.prepareAudio(44_100, true, 128_000, false, false)) {
                "No se pudo preparar el codificador de audio"
            }
            current.changeVideoSource(ScreenSource(applicationContext, projection!!))

            stopRunnable?.let(handler::removeCallbacks)
            val startRunnable = Runnable {
                try {
                    current.startStream(url)
                    updateNotification("Conectando · ${width}×${height} · ${fps} FPS")
                    if (durationMs > 0) {
                        val stop = Runnable { stopStreaming() }
                        stopRunnable = stop
                        handler.postDelayed(stop, durationMs)
                    }
                } catch (error: Exception) {
                    Log.e(TAG, "No se pudo iniciar el directo", error)
                    showToast("No se pudo iniciar: ${error.localizedMessage}")
                    stopStreaming()
                }
            }
            handler.postDelayed(startRunnable, delayMs.coerceAtLeast(0L))
            updateNotification(if (delayMs > 0) "Inicio programado" else "Iniciando retransmisión…")
        } catch (error: Exception) {
            Log.e(TAG, "Error preparando retransmisión", error)
            showToast(error.localizedMessage ?: "Error al preparar el directo")
            stopStreaming()
        }
        return START_NOT_STICKY
    }

    private fun stopStreaming() {
        stopRunnable?.let(handler::removeCallbacks)
        stopRunnable = null
        try { stream?.stopStream() } catch (error: Exception) { Log.w(TAG, "Error al detener stream", error) }
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        stopRunnable?.let(handler::removeCallbacks)
        try { stream?.stopStream() } catch (_: Exception) {}
        try { stream?.release() } catch (_: Exception) {}
        stream = null
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConnectionStarted(url: String) {
        updateNotification("Conectando con la plataforma…")
    }
    override fun onConnectionSuccess() {
        updateNotification("DIRECTO EN EMISIÓN · 60 FPS objetivo")
        showToast("Conexión de directo establecida")
    }
    override fun onConnectionFailed(reason: String) {
        showToast("Falló la conexión: $reason")
        stopStreaming()
    }
    override fun onNewBitrate(bitrate: Long) {
        updateNotification("En directo · ${bitrate / 1000} kbps")
    }
    override fun onDisconnect() {
        showToast("Retransmisión desconectada")
    }
    override fun onAuthError() {
        showToast("La plataforma rechazó la clave de emisión")
        stopStreaming()
    }
    override fun onAuthSuccess() {
        Log.i(TAG, "Autenticación RTMP correcta")
    }

    private fun showToast(message: String) {
        handler.post { Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show() }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Retransmisión GD Dual", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(message: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION") Notification.Builder(this)
        }
        return builder.setContentTitle("GD Dual app")
            .setContentText(message)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(message))
    }

    companion object {
        const val ACTION_START = "com.sfj3861.gddualapp.stream.START"
        const val ACTION_STOP = "com.sfj3861.gddualapp.stream.STOP"
        const val EXTRA_RESULT_CODE = "stream_result_code"
        const val EXTRA_RESULT_DATA = "stream_result_data"
        const val EXTRA_URL = "stream_url"
        const val EXTRA_WIDTH = "stream_width"
        const val EXTRA_HEIGHT = "stream_height"
        const val EXTRA_FPS = "stream_fps"
        const val EXTRA_BITRATE = "stream_bitrate"
        const val EXTRA_DELAY_MS = "stream_delay_ms"
        const val EXTRA_DURATION_MS = "stream_duration_ms"
        private const val CHANNEL_ID = "gd_dual_live_stream"
        private const val NOTIFICATION_ID = 4103
        private const val TAG = "GDDualLiveStream"
    }
}
