package com.sfj3861.gddualapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.SurfaceTexture
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.Toast
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.gl.render.filters.CropFilterRender
import com.pedro.encoder.input.video.Camera2ApiManager
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.util.sources.video.NoVideoSource
import com.pedro.library.util.sources.video.ScreenSource
import com.pedro.library.generic.GenericStream

class LiveStreamService : Service(), ConnectChecker {
    private var stream: GenericStream? = null
    private var projection: MediaProjection? = null
    private var cameraManager: Camera2ApiManager? = null
    private var cameraThread: HandlerThread? = null
    private val handler = Handler(Looper.getMainLooper())
    private var startRunnable: Runnable? = null
    private var stopRunnable: Runnable? = null
    private var cameraFilter: CameraOverlayFilter? = null
    private var processedMicrophone: ProcessedMicrophoneSource? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        processedMicrophone = ProcessedMicrophoneSource()
        stream = GenericStream(this, this, NoVideoSource(), processedMicrophone!!)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopStreaming()
            return START_NOT_STICKY
        }
        if (intent?.action != ACTION_START) return START_NOT_STICKY

        val enableCamera = intent.getBooleanExtra(EXTRA_ENABLE_CAMERA, false)
        val notification = buildNotification("Preparando retransmisión…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (enableCamera) types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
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

            val audioPrefs = getSharedPreferences(KeyboardAudioActivity.PREFS, MODE_PRIVATE)
            processedMicrophone?.processor?.settings = KeyboardAudioSettings(
                gainDb = audioPrefs.getFloat(KeyboardAudioActivity.KEY_GAIN, 0f),
                bass = audioPrefs.getFloat(KeyboardAudioActivity.KEY_BASS, 0f),
                treble = audioPrefs.getFloat(KeyboardAudioActivity.KEY_TREBLE, 0f),
                gateDb = audioPrefs.getFloat(KeyboardAudioActivity.KEY_GATE, -54f)
            )

            val cropLeft = intent.getFloatExtra(EXTRA_CROP_LEFT, 0f).coerceIn(0f, 90f)
            val cropTop = intent.getFloatExtra(EXTRA_CROP_TOP, 0f).coerceIn(0f, 90f)
            val cropWidth = intent.getFloatExtra(EXTRA_CROP_WIDTH, 100f).coerceIn(10f, 100f - cropLeft)
            val cropHeight = intent.getFloatExtra(EXTRA_CROP_HEIGHT, 100f).coerceIn(10f, 100f - cropTop)

            val cameraFront = intent.getBooleanExtra(EXTRA_CAMERA_FRONT, true)
            val cameraX = intent.getFloatExtra(EXTRA_CAMERA_X, 72f).coerceIn(0f, 90f)
            val cameraY = intent.getFloatExtra(EXTRA_CAMERA_Y, 6f).coerceIn(0f, 90f)
            val cameraWidth = intent.getFloatExtra(EXTRA_CAMERA_WIDTH, 22f).coerceIn(8f, 60f)
            val cameraHeight = intent.getFloatExtra(EXTRA_CAMERA_HEIGHT, 16.5f).coerceIn(8f, 60f)
            val cameraCircular = intent.getBooleanExtra(EXTRA_CAMERA_CIRCULAR, true)

            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            projection = manager.getMediaProjection(resultCode, resultData)
                ?: throw IllegalStateException("Android no concedió la captura")
            val current = stream ?: throw IllegalStateException("Motor de streaming no inicializado")
            check(current.prepareVideo(width, height, bitrate, fps = fps, rotation = 0)) {
                "No se pudo preparar el codificador de vídeo"
            }
            check(current.prepareAudio(44_100, true, 128_000, false, false)) {
                "No se pudo preparar el codificador de audio"
            }

            // CropFilterRender divides by zero when a dimension is exactly 100%.
            // A 99.9% value is visually indistinguishable from the full edge and remains stable.
            if (cropLeft > 0.05f || cropTop > 0.05f || cropWidth < 99.95f || cropHeight < 99.95f) {
                val safeWidth = cropWidth.coerceAtMost(99.9f)
                val safeHeight = cropHeight.coerceAtMost(99.9f)
                val cropFilter = CropFilterRender().apply {
                    setCropArea(cropLeft, cropTop, safeWidth, safeHeight)
                }
                current.getGlInterface().addFilter(cropFilter)
            }

            if (enableCamera) {
                val filter = CameraOverlayFilter(
                    if (cameraCircular) R.raw.camera_circle_fragment else R.raw.camera_rect_fragment
                ) { surfaceTexture ->
                    startCamera(surfaceTexture, cameraFront, fps)
                }.apply {
                    setScale(cameraWidth, cameraHeight)
                    setPosition(cameraX.coerceAtMost(100f - cameraWidth), cameraY.coerceAtMost(100f - cameraHeight))
                }
                cameraFilter = filter
                current.getGlInterface().addFilter(filter)
            }

            projection?.let { current.changeVideoSource(ScreenSource(applicationContext, it)) }

            startRunnable?.let(handler::removeCallbacks)
            stopRunnable?.let(handler::removeCallbacks)
            val pendingStart = Runnable {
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
            startRunnable = pendingStart
            handler.postDelayed(pendingStart, delayMs.coerceAtLeast(0L))
            updateNotification(if (delayMs > 0) "Inicio programado" else "Iniciando retransmisión…")
        } catch (error: Exception) {
            Log.e(TAG, "Error preparando retransmisión", error)
            showToast(error.localizedMessage ?: "Error al preparar el directo")
            stopStreaming()
        }
        return START_NOT_STICKY
    }

    private fun startCamera(surfaceTexture: SurfaceTexture, front: Boolean, fps: Int) {
        try {
            val manager = Camera2ApiManager(applicationContext)
            cameraManager = manager
            val thread = HandlerThread("GDDualCameraOverlay")
            thread.start()
            cameraThread = thread
            Handler(thread.looper).post {
                try {
                    val facing = if (front) CameraHelper.Facing.FRONT else CameraHelper.Facing.BACK
                    manager.prepareCamera(surfaceTexture, 640, 480, fps.coerceIn(15, 60), facing)
                    manager.openCameraFacing(facing)
                    Log.i(TAG, "Camera overlay started")
                } catch (error: Exception) {
                    Log.e(TAG, "Camera overlay could not start", error)
                    showToast("No se pudo abrir la cámara: ${error.localizedMessage}")
                }
            }
        } catch (error: Exception) {
            Log.e(TAG, "Camera setup failed", error)
            showToast("Error preparando la cámara")
        }
    }

    private fun stopStreaming() {
        startRunnable?.let(handler::removeCallbacks)
        stopRunnable?.let(handler::removeCallbacks)
        startRunnable = null
        stopRunnable = null
        try { cameraManager?.closeCamera() } catch (error: Exception) { Log.w(TAG, "Error cerrando cámara", error) }
        cameraManager = null
        cameraThread?.quitSafely()
        cameraThread = null
        try { stream?.stopStream() } catch (error: Exception) { Log.w(TAG, "Error al detener stream", error) }
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        cameraFilter = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        startRunnable?.let(handler::removeCallbacks)
        stopRunnable?.let(handler::removeCallbacks)
        try { cameraManager?.closeCamera() } catch (_: Exception) {}
        cameraManager = null
        cameraThread?.quitSafely()
        cameraThread = null
        try { stream?.stopStream() } catch (_: Exception) {}
        try { stream?.release() } catch (_: Exception) {}
        stream = null
        try { projection?.stop() } catch (_: Exception) {}
        projection = null
        cameraFilter = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onConnectionStarted(url: String) {
        updateNotification("Conectando con la plataforma…")
    }
    override fun onConnectionSuccess() {
        updateNotification("DIRECTO EN EMISIÓN · cámara y recorte activos")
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
        const val EXTRA_ENABLE_CAMERA = "stream_enable_camera"
        const val EXTRA_CAMERA_FRONT = "stream_camera_front"
        const val EXTRA_CAMERA_X = "stream_camera_x"
        const val EXTRA_CAMERA_Y = "stream_camera_y"
        const val EXTRA_CAMERA_WIDTH = "stream_camera_width"
        const val EXTRA_CAMERA_HEIGHT = "stream_camera_height"
        const val EXTRA_CAMERA_CIRCULAR = "stream_camera_circular"
        const val EXTRA_CROP_LEFT = "stream_crop_left"
        const val EXTRA_CROP_TOP = "stream_crop_top"
        const val EXTRA_CROP_WIDTH = "stream_crop_width"
        const val EXTRA_CROP_HEIGHT = "stream_crop_height"
        private const val CHANNEL_ID = "gd_dual_live_stream"
        private const val NOTIFICATION_ID = 4103
        private const val TAG = "GDDualLiveStream"
    }
}
