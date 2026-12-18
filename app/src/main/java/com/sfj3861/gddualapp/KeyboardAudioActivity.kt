package com.sfj3861.gddualapp

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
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
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class KeyboardAudioActivity : ComponentActivity() {
    private val analyzer = KeyboardAudioAnalyzer()
    private var startAfterPermission: (() -> Unit)? = null
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startAfterPermission?.invoke()
        else Toast.makeText(this, "Hace falta el micrófono para analizar el teclado.", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppDisplayMode.apply(this)
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        setContent {
            MaterialTheme {
                var gain by remember { mutableFloatStateOf(prefs.getFloat(KEY_GAIN, 0f)) }
                var bass by remember { mutableFloatStateOf(prefs.getFloat(KEY_BASS, 0f)) }
                var treble by remember { mutableFloatStateOf(prefs.getFloat(KEY_TREBLE, 0f)) }
                var gate by remember { mutableFloatStateOf(prefs.getFloat(KEY_GATE, -54f)) }
                var running by remember { mutableStateOf(false) }
                var metrics by remember { mutableStateOf(KeyboardAudioMetrics()) }
                var error by remember { mutableStateOf<String?>(null) }

                fun save() {
                    prefs.edit().putFloat(KEY_GAIN, gain).putFloat(KEY_BASS, bass)
                        .putFloat(KEY_TREBLE, treble).putFloat(KEY_GATE, gate).apply()
                }
                fun startAnalyzer() {
                    try {
                        analyzer.start { value -> runOnUiThread { metrics = value } }
                        running = true
                        error = null
                    } catch (e: Exception) {
                        running = false
                        error = e.localizedMessage ?: "No se pudo iniciar el analizador"
                    }
                }
                DisposableEffect(Unit) {
                    onDispose { analyzer.stop() }
                }

                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Analizador de teclado", style = MaterialTheme.typography.headlineSmall)
                    Text("Acerca el micrófono al teclado y pulsa varias teclas. El análisis es en directo y no guarda ni envía grabaciones.")
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Análisis en tiempo real", style = MaterialTheme.typography.titleMedium)
                            Text("Nivel medio: ${metrics.levelDb.toInt()} dBFS")
                            Text("Pico: ${metrics.peakDb.toInt()} dBFS")
                            Text("Ataques detectados: ${metrics.attacksPerSecond.toInt()} por segundo")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {
                                    if (running) { analyzer.stop(); running = false }
                                    else if (ContextCompat.checkSelfPermission(this@KeyboardAudioActivity, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startAnalyzer()
                                    else { startAfterPermission = ::startAnalyzer; permission.launch(Manifest.permission.RECORD_AUDIO) }
                                }) { Text(if (running) "Detener análisis" else "Analizar teclado") }
                                OutlinedButton(onClick = { metrics = KeyboardAudioMetrics() }) { Text("Limpiar") }
                            }
                            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Perfiles rápidos", style = MaterialTheme.typography.titleMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { gain = 0f; bass = 0f; treble = 0f; gate = -54f; save() }) { Text("Natural") }
                                OutlinedButton(onClick = { gain = 2f; bass = -2f; treble = 7f; gate = -48f; save() }) { Text("Clicky") }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { gain = 1f; bass = 7f; treble = -3f; gate = -54f; save() }) { Text("Cálido") }
                                OutlinedButton(onClick = { gain = 2f; bass = -2f; treble = 3f; gate = -42f; save() }) { Text("Limpio") }
                            }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Modificar sonido", style = MaterialTheme.typography.titleMedium)
                            Text("Ganancia: ${gain.toInt()} dB")
                            Slider(value = gain, onValueChange = { gain = it }, valueRange = -12f..12f, onValueChangeFinished = ::save)
                            Text("Graves: ${bass.toInt()} dB")
                            Slider(value = bass, onValueChange = { bass = it }, valueRange = -12f..12f, onValueChangeFinished = ::save)
                            Text("Agudos: ${treble.toInt()} dB")
                            Slider(value = treble, onValueChange = { treble = it }, valueRange = -12f..12f, onValueChangeFinished = ::save)
                            Text("Umbral de ruido: ${gate.toInt()} dB")
                            Slider(value = gate, onValueChange = { gate = it }, valueRange = -80f..-24f, onValueChangeFinished = ::save)
                            Button(onClick = ::save, modifier = Modifier.fillMaxWidth()) { Text("Guardar sonido para el directo") }
                        }
                    }
                    Text("Importante: el micrófono capta también otros sonidos cercanos. Para aislar mejor el teclado, colócalo cerca del micrófono y aleja otras fuentes de ruido.")
                }
            }
        }
    }

    override fun onDestroy() {
        analyzer.stop()
        super.onDestroy()
    }

    companion object {
        const val PREFS = "keyboard_audio"
        const val KEY_GAIN = "gain_db"
        const val KEY_BASS = "bass_db"
        const val KEY_TREBLE = "treble_db"
        const val KEY_GATE = "gate_db"
    }


    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) AppDisplayMode.apply(this)
    }}
