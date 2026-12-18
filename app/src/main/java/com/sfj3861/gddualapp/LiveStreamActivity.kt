package com.sfj3861.gddualapp

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

private data class StreamConfig(
    val url: String, val width: Int, val height: Int, val fps: Int, val bitrate: Int,
    val delayMs: Long, val durationMs: Long,
    val cameraEnabled: Boolean, val cameraFront: Boolean,
    val cameraX: Float, val cameraY: Float, val cameraWidth: Float, val cameraHeight: Float,
    val cameraCircular: Boolean,
    val cropLeft: Float, val cropTop: Float, val cropWidth: Float, val cropHeight: Float
)

class LiveStreamActivity : ComponentActivity() {
    private var pending: StreamConfig? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppDisplayMode.apply(this)
        setContent { MaterialTheme { LiveStreamScreen(onStart = ::requestAndStart, onStop = ::stopStream) } }
    }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) continueWithMicrophonePermission()
            else Toast.makeText(this, "Necesitas permitir la cámara para usar la superposición.", Toast.LENGTH_LONG).show()
        }

    private val microphonePermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) launchScreenPermission()
            else Toast.makeText(this, "Permite el micrófono para emitir audio junto al directo.", Toast.LENGTH_LONG).show()
        }

    private val captureLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == Activity.RESULT_OK && data != null) {
                val config = pending ?: return@registerForActivityResult
                val intent = Intent(this, LiveStreamService::class.java).apply {
                    action = LiveStreamService.ACTION_START
                    putExtra(LiveStreamService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(LiveStreamService.EXTRA_RESULT_DATA, data)
                    putExtra(LiveStreamService.EXTRA_URL, config.url)
                    putExtra(LiveStreamService.EXTRA_WIDTH, config.width)
                    putExtra(LiveStreamService.EXTRA_HEIGHT, config.height)
                    putExtra(LiveStreamService.EXTRA_FPS, config.fps)
                    putExtra(LiveStreamService.EXTRA_BITRATE, config.bitrate)
                    putExtra(LiveStreamService.EXTRA_DELAY_MS, config.delayMs)
                    putExtra(LiveStreamService.EXTRA_DURATION_MS, config.durationMs)
                    putExtra(LiveStreamService.EXTRA_ENABLE_CAMERA, config.cameraEnabled)
                    putExtra(LiveStreamService.EXTRA_CAMERA_FRONT, config.cameraFront)
                    putExtra(LiveStreamService.EXTRA_CAMERA_X, config.cameraX)
                    putExtra(LiveStreamService.EXTRA_CAMERA_Y, config.cameraY)
                    putExtra(LiveStreamService.EXTRA_CAMERA_WIDTH, config.cameraWidth)
                    putExtra(LiveStreamService.EXTRA_CAMERA_HEIGHT, config.cameraHeight)
                    putExtra(LiveStreamService.EXTRA_CAMERA_CIRCULAR, config.cameraCircular)
                    putExtra(LiveStreamService.EXTRA_CROP_LEFT, config.cropLeft)
                    putExtra(LiveStreamService.EXTRA_CROP_TOP, config.cropTop)
                    putExtra(LiveStreamService.EXTRA_CROP_WIDTH, config.cropWidth)
                    putExtra(LiveStreamService.EXTRA_CROP_HEIGHT, config.cropHeight)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
                finish()
            } else {
                Toast.makeText(this, "Permiso de captura cancelado.", Toast.LENGTH_SHORT).show()
            }
        }

    private fun requestAndStart(config: StreamConfig) {
        pending = config
        if (config.cameraEnabled && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        } else {
            continueWithMicrophonePermission()
        }
    }

    private fun continueWithMicrophonePermission() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            launchScreenPermission()
        }
    }

    private fun launchScreenPermission() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }

    private fun stopStream() {
        startService(Intent(this, LiveStreamService::class.java).apply { action = LiveStreamService.ACTION_STOP })
        finish()
    }


    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) AppDisplayMode.apply(this)
    }}

@Composable
private fun LiveStreamScreen(onStart: (StreamConfig) -> Unit, onStop: () -> Unit) {
    val context = LocalContext.current
    var server by remember { mutableStateOf("rtmps://") }
    var key by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("1080p60") }
    var startDelay by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(0f) }

    var cameraEnabled by remember { mutableStateOf(false) }
    var cameraFront by remember { mutableStateOf(true) }
    var cameraCircular by remember { mutableStateOf(true) }
    var cameraWidth by remember { mutableFloatStateOf(22f) }
    var cameraX by remember { mutableFloatStateOf(72f) }
    var cameraY by remember { mutableFloatStateOf(6f) }

    var cropLeft by remember { mutableFloatStateOf(0f) }
    var cropTop by remember { mutableFloatStateOf(0f) }
    var cropWidth by remember { mutableFloatStateOf(100f) }
    var cropHeight by remember { mutableFloatStateOf(100f) }
    var editMode by remember { mutableStateOf("CROP") }

    val qualities = mapOf(
        "1080p60" to intArrayOf(1920, 1080, 60, 8_000_000),
        "720p60" to intArrayOf(1280, 720, 60, 5_000_000),
        "1080p30" to intArrayOf(1920, 1080, 30, 6_000_000)
    )
    val valid = (server.startsWith("rtmp://") || server.startsWith("rtmps://")) && key.isNotBlank()
    val cameraHeight = if (cameraCircular) cameraWidth * (16f / 9f) else cameraWidth * (4f / 3f)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Estudio de directos", style = MaterialTheme.typography.headlineSmall)
        Text("Selecciona el encuadre y configura la cámara antes de autorizar la captura.")

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Destino de emisión", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(value = server, onValueChange = { server = it }, label = { Text("Servidor RTMP / RTMPS") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(value = key, onValueChange = { key = it }, label = { Text("Clave de emisión") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text("La clave se oculta en pantalla y no se guarda.")
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Calidad de salida", style = MaterialTheme.typography.titleMedium)
                qualities.keys.forEach { option ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(option)
                        Switch(checked = quality == option, onCheckedChange = { if (it) quality = option })
                    }
                }
                val selected = qualities.getValue(quality)
                Text("Objetivo: ${selected[0]}×${selected[1]} · ${selected[2]} FPS · ${selected[3] / 1_000_000} Mbps")
                Text("La calidad final depende del codificador, el rendimiento y la subida de red.")
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Encuadre que se retransmitirá", style = MaterialTheme.typography.titleMedium)
                Text("Arrastra sobre la vista previa para dibujar el rectángulo de captura.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (editMode == "CROP") Button(onClick = { editMode = "CROP" }) { Text("Editar recorte") }
                    else OutlinedButton(onClick = { editMode = "CROP" }) { Text("Editar recorte") }
                    if (editMode == "CAMERA") Button(onClick = { editMode = "CAMERA" }, enabled = cameraEnabled) { Text("Mover cámara") }
                    else OutlinedButton(onClick = { editMode = "CAMERA" }, enabled = cameraEnabled) { Text("Mover cámara") }
                }
                CaptureLayoutPreview(
                    cropLeft = cropLeft / 100f, cropTop = cropTop / 100f,
                    cropWidth = cropWidth / 100f, cropHeight = cropHeight / 100f,
                    cameraEnabled = cameraEnabled, cameraCircular = cameraCircular,
                    cameraX = cameraX / 100f, cameraY = cameraY / 100f,
                    cameraWidth = cameraWidth / 100f, cameraHeight = cameraHeight / 100f,
                    editMode = editMode,
                    onCropChanged = { left, top, width, height ->
                        cropLeft = left * 100f
                        cropTop = top * 100f
                        cropWidth = width * 100f
                        cropHeight = height * 100f
                    },
                    onCameraMoved = { x, y ->
                        cameraX = x.coerceIn(0f, 100f - cameraWidth)
                        cameraY = y.coerceIn(0f, 100f - cameraHeight)
                    }
                )
                Text("Recorte: X ${cropLeft.toInt()}% · Y ${cropTop.toInt()}% · ${cropWidth.toInt()}% × ${cropHeight.toInt()}%")
                Text("Ancho: ${cropWidth.toInt()}%")
                Slider(value = cropWidth, onValueChange = { cropWidth = it.coerceAtMost(100f - cropLeft) }, valueRange = 10f..(100f - cropLeft).coerceAtLeast(10f))
                Text("Alto: ${cropHeight.toInt()}%")
                Slider(value = cropHeight, onValueChange = { cropHeight = it.coerceAtMost(100f - cropTop) }, valueRange = 10f..(100f - cropTop).coerceAtLeast(10f))
                Text("El recorte se aplica a la señal que entra al codificador.")
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Cámara superpuesta", style = MaterialTheme.typography.titleMedium)
                    Switch(checked = cameraEnabled, onCheckedChange = { cameraEnabled = it })
                }
                if (cameraEnabled) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { cameraFront = true }, enabled = !cameraFront) { Text("Frontal") }
                        OutlinedButton(onClick = { cameraFront = false }, enabled = cameraFront) { Text("Trasera") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { cameraCircular = true }, enabled = !cameraCircular) { Text("Circular") }
                        OutlinedButton(onClick = { cameraCircular = false }, enabled = cameraCircular) { Text("Rectangular") }
                    }
                    Text("Tamaño: ${cameraWidth.toInt()}% del ancho de salida")
                    Slider(value = cameraWidth, onValueChange = {
                        cameraWidth = it
                        cameraX = cameraX.coerceAtMost(100f - it)
                    }, valueRange = 10f..40f)
                    Text("Posición horizontal: ${cameraX.toInt()}%")
                    Slider(value = cameraX, onValueChange = { cameraX = it }, valueRange = 0f..(100f - cameraWidth).coerceAtLeast(0f))
                    Text("Posición vertical: ${cameraY.toInt()}%")
                    Slider(value = cameraY, onValueChange = { cameraY = it }, valueRange = 0f..(100f - cameraHeight).coerceAtLeast(0f))
                    Text("También puedes elegir «Mover cámara» y arrastrarla en la vista previa.")
                } else {
                    Text("Activa la cámara para añadirla a la retransmisión.")
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Sonido del teclado", style = MaterialTheme.typography.titleMedium)
                Text("Analiza el sonido captado por el micrófono y ajusta graves, agudos, ganancia y umbral de ruido. Los cambios se aplican al audio del directo.")
                OutlinedButton(onClick = {
                    context.startActivity(Intent(context, KeyboardAudioActivity::class.java))
                }, modifier = Modifier.fillMaxWidth()) { Text("ANALIZAR Y MODIFICAR TECLADO") }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Programación", style = MaterialTheme.typography.titleMedium)
                Text("Retraso antes de empezar: ${startDelay.toInt()} segundos")
                Slider(value = startDelay, onValueChange = { startDelay = it }, valueRange = 0f..300f)
                Text("Duración automática: ${if (duration == 0f) "Sin límite" else "${duration.toInt()} minutos"}")
                Slider(value = duration, onValueChange = { duration = it }, valueRange = 0f..240f)
            }
        }

        Button(
            onClick = {
                val selected = qualities.getValue(quality)
                onStart(StreamConfig(
                    url = server.trimEnd('/') + "/" + key.trim(),
                    width = selected[0], height = selected[1], fps = selected[2], bitrate = selected[3],
                    delayMs = startDelay.toLong() * 1000L, durationMs = duration.toLong() * 60_000L,
                    cameraEnabled = cameraEnabled, cameraFront = cameraFront,
                    cameraX = cameraX, cameraY = cameraY, cameraWidth = cameraWidth,
                    cameraHeight = cameraHeight, cameraCircular = cameraCircular,
                    cropLeft = cropLeft, cropTop = cropTop, cropWidth = cropWidth, cropHeight = cropHeight
                ))
            },
            enabled = valid, modifier = Modifier.fillMaxWidth()
        ) { Text("AUTORIZAR PANTALLA Y EMPEZAR") }
        OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("DETENER DIRECTO ACTIVO") }
    }
}

@Composable
private fun CaptureLayoutPreview(
    cropLeft: Float, cropTop: Float, cropWidth: Float, cropHeight: Float,
    cameraEnabled: Boolean, cameraCircular: Boolean,
    cameraX: Float, cameraY: Float, cameraWidth: Float, cameraHeight: Float,
    editMode: String,
    onCropChanged: (Float, Float, Float, Float) -> Unit,
    onCameraMoved: (Float, Float) -> Unit
) {
    val latestCameraX by rememberUpdatedState(cameraX)
    val latestCameraY by rememberUpdatedState(cameraY)
    Canvas(
        Modifier.fillMaxWidth().height(210.dp).background(Color(0xFF101820))
            .pointerInput(editMode) {
                var anchor = Offset.Zero
                var startCameraX = 0f
                var startCameraY = 0f
                detectDragGestures(
                    onDragStart = { point ->
                        anchor = Offset(point.x / size.width, point.y / size.height)
                        startCameraX = latestCameraX
                        startCameraY = latestCameraY
                    },
                    onDrag = { change, _ ->
                        val point = Offset(
                            (change.position.x / size.width).coerceIn(0f, 1f),
                            (change.position.y / size.height).coerceIn(0f, 1f)
                        )
                        if (editMode == "CROP") {
                            val left = min(anchor.x, point.x)
                            val top = min(anchor.y, point.y)
                            val width = max(0.10f, abs(point.x - anchor.x))
                            val height = max(0.10f, abs(point.y - anchor.y))
                            onCropChanged(
                                left.coerceIn(0f, 0.9f),
                                top.coerceIn(0f, 0.9f),
                                width.coerceAtMost(1f - left),
                                height.coerceAtMost(1f - top)
                            )
                        } else {
                            onCameraMoved(
                                startCameraX + (point.x - anchor.x) * 100f,
                                startCameraY + (point.y - anchor.y) * 100f
                            )
                        }
                        change.consume()
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val cell = 32.dp.toPx()
        for (x in 0..(w / cell).toInt()) drawLine(Color.White.copy(alpha = 0.06f), Offset(x * cell, 0f), Offset(x * cell, h), 1f)
        for (y in 0..(h / cell).toInt()) drawLine(Color.White.copy(alpha = 0.06f), Offset(0f, y * cell), Offset(w, y * cell), 1f)

        drawRect(Color(0xFF4C8DFF).copy(alpha = 0.20f), Offset(cropLeft * w, cropTop * h), Size(cropWidth * w, cropHeight * h))
        drawRect(Color(0xFF8AB4F8), Offset(cropLeft * w, cropTop * h), Size(cropWidth * w, cropHeight * h), style = Stroke(width = 3.dp.toPx()))

        if (cameraEnabled) {
            val cameraLeft = cameraX * w
            val cameraTop = cameraY * h
            val cameraW = cameraWidth * w
            val cameraH = cameraHeight * h
            if (cameraCircular) {
                drawCircle(Color(0xFF7DE0B5), min(cameraW, cameraH) / 2f, Offset(cameraLeft + cameraW / 2f, cameraTop + cameraH / 2f), style = Stroke(width = 3.dp.toPx()))
            } else {
                drawRoundRect(
                    Color(0xFF7DE0B5), Offset(cameraLeft, cameraTop), Size(cameraW, cameraH),
                    androidx.compose.ui.geometry.CornerRadius(8.dp.toPx()), style = Stroke(width = 3.dp.toPx())
                )
            }
        }
    }
}
