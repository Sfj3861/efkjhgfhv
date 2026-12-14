package com.sfj3861.gddualapp

import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp

class LiveStreamActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { LiveStreamScreen(onStart = ::requestAndStart, onStop = ::stopStream) } }
    }

    private fun requestAndStart(url: String, width: Int, height: Int, fps: Int, bitrate: Int, delayMs: Long, durationMs: Long) {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val launcherIntent = manager.createScreenCaptureIntent()
        pending = PendingStream(url, width, height, fps, bitrate, delayMs, durationMs)
        captureLauncher.launch(launcherIntent)
    }

    private val captureLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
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
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
            finish()
        }
    }

    private fun stopStream() {
        startService(Intent(this, LiveStreamService::class.java).apply { action = LiveStreamService.ACTION_STOP })
        finish()
    }

    private data class PendingStream(
        val url: String, val width: Int, val height: Int, val fps: Int,
        val bitrate: Int, val delayMs: Long, val durationMs: Long
    )
    private var pending: PendingStream? = null
}

@Composable
private fun LiveStreamScreen(
    onStart: (String, Int, Int, Int, Int, Long, Long) -> Unit,
    onStop: () -> Unit
) {
    var server by remember { mutableStateOf("rtmps://") }
    var key by remember { mutableStateOf("") }
    var quality by remember { mutableStateOf("1080p60") }
    var startDelay by remember { mutableFloatStateOf(0f) }
    var duration by remember { mutableFloatStateOf(0f) }
    var showKey by remember { mutableStateOf(false) }
    val qualities = mapOf(
        "1080p60" to intArrayOf(1920, 1080, 60, 8_000_000),
        "720p60" to intArrayOf(1280, 720, 60, 5_000_000),
        "1080p30" to intArrayOf(1920, 1080, 30, 6_000_000)
    )
    val valid = (server.startsWith("rtmp://") || server.startsWith("rtmps://")) && key.isNotBlank()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Estudio de directos", style = MaterialTheme.typography.headlineSmall)
        Text("Motor RTMP con codificación H.264/AAC por hardware cuando el dispositivo la admite.")
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Destino de emisión", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = server, onValueChange = { server = it },
                    label = { Text("Servidor RTMP / RTMPS") },
                    supportingText = { Text("Introduce la dirección de emisión proporcionada por tu plataforma.") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    value = key, onValueChange = { key = it },
                    label = { Text("Clave de emisión") },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Text("La clave se oculta en pantalla y no se guarda en la aplicación.")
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
                Text("Los 60 FPS y 1080p dependen del codificador, el rendimiento y la subida de red.")
            }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Programación", style = MaterialTheme.typography.titleMedium)
                Text("Retraso antes de empezar: ${startDelay.toInt()} segundos")
                Slider(value = startDelay, onValueChange = { startDelay = it }, valueRange = 0f..300f)
                Text("Duración automática: ${if (duration == 0f) "Sin límite" else "${duration.toInt()} minutos"}")
                Slider(value = duration, onValueChange = { duration = it }, valueRange = 0f..240f)
                Text("El permiso de captura se solicita antes de programar el inicio. La app debe permanecer autorizada para capturar.")
            }
        }
        Button(
            onClick = {
                val selected = qualities.getValue(quality)
                onStart(
                    server.trimEnd('/') + "/" + key.trim(),
                    selected[0], selected[1], selected[2], selected[3],
                    startDelay.toLong() * 1000L,
                    duration.toLong() * 60_000L
                )
            },
            enabled = valid,
            modifier = Modifier.fillMaxWidth()
        ) { Text("AUTORIZAR PANTALLA Y EMPEZAR") }
        OutlinedButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) { Text("DETENER DIRECTO ACTIVO") }
        Text(
            "Primera fase: emite la pantalla completa. El recorte seleccionable, la cámara superpuesta y el Replay Buffer se incorporarán en la siguiente fase; todavía no están activos.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
