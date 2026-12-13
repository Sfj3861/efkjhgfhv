package com.sfj3861.gddualapp

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.lifecycle.LifecycleService
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.core.content.ContextCompat
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * First capture milestone: MediaProjection -> VirtualDisplay -> MediaRecorder surface.
 * Video-only intentionally: microphone/audio routing will be implemented as separate tracks.
 */
class CaptureService : LifecycleService() {

    private var recorder: MediaRecorder? = null
    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var outputFile: File? = null
    private var isRecording = false
    private var cameraProvider: ProcessCameraProvider? = null
    private var cameraRecording: Recording? = null
    private var microphoneRecorder: MicrophoneRecorder? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopCapture(showToast = false)
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) {
            stopCapture(showToast = true)
            stopSelf()
            return START_NOT_STICKY
        }

        if (intent?.action != ACTION_START || isRecording) return START_NOT_STICKY

        val enableCamera = intent.getBooleanExtra(EXTRA_ENABLE_CAMERA, false)
        val enableMicrophone = intent.getBooleanExtra(EXTRA_ENABLE_MICROPHONE, false)
        startAsForeground(enableCamera, enableMicrophone)
        val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
        val data = getCaptureIntent(intent)
        if (data == null) {
            fail("No se recibió el permiso de captura de pantalla.")
            return START_NOT_STICKY
        }

        try {
            startCapture(resultCode, data, enableCamera, intent.getBooleanExtra(EXTRA_FRONT_CAMERA, true), enableMicrophone)
        } catch (error: Exception) {
            Log.e(TAG, "No se pudo iniciar la captura", error)
            fail("No se pudo iniciar la grabación: ${error.localizedMessage ?: "error desconocido"}")
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun getCaptureIntent(intent: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }

    private fun startAsForeground(enableCamera: Boolean, enableMicrophone: Boolean) {
        createNotificationChannel()
        val notification = buildNotification("Preparando captura…")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    var serviceTypes = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                    if (enableCamera) serviceTypes = serviceTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    if (enableMicrophone) serviceTypes = serviceTypes or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    serviceTypes
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                }
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startCapture(resultCode: Int, data: Intent, enableCamera: Boolean, useFrontCamera: Boolean, enableMicrophone: Boolean) {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, data)
            ?: throw IllegalStateException("Android no concedió MediaProjection")

        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(Context.WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)

        val sourceWidth = metrics.widthPixels
        val sourceHeight = metrics.heightPixels
        require(sourceWidth > 0 && sourceHeight > 0) { "Resolución de pantalla no válida" }

        // Cap the encoder input to 1920 px on its longest side to reduce GPU/codec load.
        // VirtualDisplay scales the mirrored display into this output size.
        val scale = minOf(1f, 1920f / maxOf(sourceWidth, sourceHeight))
        val width = ((sourceWidth * scale).toInt() / 16) * 16
        val height = ((sourceHeight * scale).toInt() / 16) * 16
        val density = metrics.densityDpi

        val directory = File(getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Recordings")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("No se pudo crear la carpeta de grabaciones")
        }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        outputFile = File(directory, "GDDual_${stamp}.mp4")

        val videoRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
        recorder = videoRecorder

        videoRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        videoRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        videoRecorder.setOutputFile(outputFile!!.absolutePath)
        videoRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        videoRecorder.setVideoSize(width, height)
        videoRecorder.setVideoFrameRate(60)
        val pixels = width.toLong() * height.toLong()
        val bitRate = (pixels * 60L / 8L).coerceIn(6_000_000L, 24_000_000L).toInt()
        videoRecorder.setVideoEncodingBitRate(bitRate)
        videoRecorder.prepare()

        val surface = videoRecorder.surface
        projection?.registerCallback(projectionCallback, null)
        virtualDisplay = projection?.createVirtualDisplay(
            "GD Dual app screen capture",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            surface,
            null,
            null
        ) ?: throw IllegalStateException("No se pudo crear la pantalla virtual")

        videoRecorder.start()
        isRecording = true
        if (enableCamera) startCameraRecording(directory, stamp, useFrontCamera)
        val microphoneStarted = enableMicrophone && startMicrophoneRecording(directory, stamp)
        val activeTracks = buildList {
            add("pantalla")
            if (enableCamera) add("cámara")
            if (microphoneStarted) add("micrófono")
        }.joinToString(" + ")
        updateNotification("Grabando: $activeTracks")
        Toast.makeText(this, "Grabación iniciada: $activeTracks", Toast.LENGTH_SHORT).show()
    }

    private fun startCameraRecording(directory: File, stamp: String, useFrontCamera: Boolean) {
        if (checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Permiso de cámara no concedido; continúa solo la grabación de pantalla.", Toast.LENGTH_LONG).show()
            return
        }

        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            try {
                val provider = providerFuture.get()
                cameraProvider = provider
                val recorder = Recorder.Builder().build()
                val videoCapture = VideoCapture.withOutput(recorder)
                val selector = CameraSelector.Builder()
                    .requireLensFacing(if (useFrontCamera) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK)
                    .build()
                provider.unbindAll()
                provider.bindToLifecycle(this, selector, videoCapture)
                val cameraFile = File(directory, "GDDual_Camera_" + stamp + ".mp4")
                val outputOptions = FileOutputOptions.Builder(cameraFile).build()
                cameraRecording = recorder.prepareRecording(this, outputOptions)
                    .start(ContextCompat.getMainExecutor(this)) { event ->
                        if (event is androidx.camera.video.VideoRecordEvent.Finalize) {
                            if (event.hasError()) {
                                Log.e(TAG, "La grabación de cámara terminó con error: " + event.error)
                                cameraFile.delete()
                                Toast.makeText(this, "La cámara no pudo guardar el vídeo.", Toast.LENGTH_LONG).show()
                            } else {
                                Log.i(TAG, "Vídeo de cámara guardado: " + cameraFile.absolutePath)
                            }
                        }
                    }
            } catch (error: Exception) {
                Log.e(TAG, "No se pudo iniciar la cámara", error)
                Toast.makeText(this, "No se pudo iniciar la cámara: " + error.localizedMessage, Toast.LENGTH_LONG).show()
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun startMicrophoneRecording(directory: File, stamp: String): Boolean {
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Permiso de micrófono no concedido; continúa sin pista de voz.", Toast.LENGTH_LONG).show()
            return false
        }

        val file = File(directory, "GDDual_Microphone_" + stamp + ".m4a")
        try {
            microphoneRecorder = MicrophoneRecorder(this, file).also { it.start() }
            return true
        } catch (error: Exception) {
            microphoneRecorder = null
            Log.e(TAG, "No se pudo iniciar el micrófono", error)
            Toast.makeText(this, "No se pudo iniciar el micrófono: " + error.localizedMessage, Toast.LENGTH_LONG).show()
            return false
        }
    }

    private fun stopCapture(showToast: Boolean) {
        try { microphoneRecorder?.stop() } catch (error: Exception) { Log.w(TAG, "Error al detener micrófono", error) }
        microphoneRecorder = null
        isRecording = false
        try { cameraRecording?.stop() } catch (error: Exception) { Log.w(TAG, "Error al detener cámara", error) }
        cameraRecording = null
        try { cameraProvider?.unbindAll() } catch (_: Exception) { }
        cameraProvider = null

        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        }
        virtualDisplay = null

        try {
            recorder?.stop()
        } catch (error: RuntimeException) {
            outputFile?.delete()
            Log.w(TAG, "Grabación demasiado corta o inválida; archivo descartado", error)
        }
        try {
            recorder?.reset()
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null

        try {
            projection?.unregisterCallback(projectionCallback)
            projection?.stop()
        } catch (_: Exception) {
        }
        projection = null

        val savedFile = outputFile
        outputFile = null
        if (showToast && savedFile?.exists() == true) {
            Toast.makeText(this, "Vídeo guardado en: ${savedFile.absolutePath}", Toast.LENGTH_LONG).show()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private fun fail(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        stopCapture(showToast = false)
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Grabación de pantalla",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("GD Dual app")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, buildNotification(text))
    }

    override fun onDestroy() {
        stopCapture(showToast = false)
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.sfj3861.gddualapp.action.START_CAPTURE"
        const val ACTION_STOP = "com.sfj3861.gddualapp.action.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "capture_result_code"
        const val EXTRA_RESULT_DATA = "capture_result_data"
        const val EXTRA_ENABLE_CAMERA = "capture_enable_camera"
        const val EXTRA_FRONT_CAMERA = "capture_front_camera"
        const val EXTRA_ENABLE_MICROPHONE = "capture_enable_microphone"

        private const val TAG = "GDDualCapture"
        private const val CHANNEL_ID = "gd_dual_capture"
        private const val NOTIFICATION_ID = 4102
    }
}
