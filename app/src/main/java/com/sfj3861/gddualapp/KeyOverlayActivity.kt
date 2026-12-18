package com.sfj3861.gddualapp

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val keyPalette = mapOf(
    "P" to Color(0xFFB78AE8), "F" to Color(0xFFB78AE8),
    "Q" to Color(0xFF3995F5), "W" to Color(0xFF3995F5), "E" to Color(0xFF3995F5),
    "Z" to Color(0xFF36B66B), "X" to Color(0xFF36B66B),
    "R" to Color(0xFFF39A38),
    "U" to Color(0xFFE7C83B), "I" to Color(0xFFE7C83B), "O" to Color(0xFFE7C83B)
)

class KeyOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppDisplayMode.apply(this)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101216)) {
                    KeyOverlaySettings()
                }
            }
        }
    }


    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) AppDisplayMode.apply(this)
    }}

@Composable
private fun KeyOverlaySettings() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember { context.getSharedPreferences("key_overlay", Context.MODE_PRIVATE) }
    var enabled by remember { mutableStateOf(prefs.getBoolean("enabled", true)) }
    var showLegend by remember { mutableStateOf(prefs.getBoolean("show_legend", true)) }
    var legendSide by remember { mutableStateOf(prefs.getString("legend_side", "Lateral") ?: "Lateral") }
    var horizontal by remember { mutableStateOf(prefs.getBoolean("horizontal", true)) }
    var includeRecording by remember { mutableStateOf(prefs.getBoolean("recording", true)) }
    var includeStream by remember { mutableStateOf(prefs.getBoolean("stream", true)) }
    var keySize by remember { mutableFloatStateOf(prefs.getFloat("key_size", 1f)) }
    var opacity by remember { mutableFloatStateOf(prefs.getFloat("opacity", 0.92f)) }
    var exitMs by remember { mutableFloatStateOf(prefs.getFloat("exit_ms", 180f)) }
    var labelP by remember { mutableStateOf(prefs.getString("label_p", "Saltar P1") ?: "Saltar P1") }
    var labelF by remember { mutableStateOf(prefs.getString("label_f", "Saltar P2") ?: "Saltar P2") }
    var labelQ by remember { mutableStateOf(prefs.getString("label_q", "StartPos anterior") ?: "StartPos anterior") }
    var labelW by remember { mutableStateOf(prefs.getString("label_w", "StartPos 0") ?: "StartPos 0") }
    var labelE by remember { mutableStateOf(prefs.getString("label_e", "Siguiente StartPos") ?: "Siguiente StartPos") }
    var labelZ by remember { mutableStateOf(prefs.getString("label_z", "Colocar checkpoint") ?: "Colocar checkpoint") }
    var labelX by remember { mutableStateOf(prefs.getString("label_x", "Quitar checkpoint") ?: "Quitar checkpoint") }
    var labelR by remember { mutableStateOf(prefs.getString("label_r", "Reiniciar nivel") ?: "Reiniciar nivel") }
    var labelU by remember { mutableStateOf(prefs.getString("label_u", "Show Trajectory Hitboxes") ?: "Show Trajectory Hitboxes") }
    var labelI by remember { mutableStateOf(prefs.getString("label_i", "Ignore Damage") ?: "Ignore Damage") }
    var labelO by remember { mutableStateOf(prefs.getString("label_o", "Show Hitboxes") ?: "Show Hitboxes") }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("KeyOverlay", color = Color.White, style = MaterialTheme.typography.headlineMedium)
        Text("Personaliza las teclas que aparecerán en la grabación y en el directo. No se dibujan sobre la pantalla de Geometry Dash.", color = Color(0xFFADB4C0))

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2028))) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Vista previa de colores", color = Color.White, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("P", "F", "Q", "W", "E").forEach { KeyTile(it) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Z", "X", "R", "U", "I", "O").forEach { KeyTile(it) }
                }
                Text("Lila: P/F · Azul: Q/W/E · Verde: Z/X · Naranja: R · Amarillo: U/I/O", color = Color(0xFFADB4C0), style = MaterialTheme.typography.bodySmall)
            }
        }

        SettingSwitch("Activar KeyOverlay", enabled) { enabled = it }
        SettingSwitch("Incluir en grabaciones", includeRecording) { includeRecording = it }
        SettingSwitch("Incluir en directos", includeStream) { includeStream = it }
        SettingSwitch("Mostrar leyenda", showLegend) { showLegend = it }

        if (showLegend) {
            Text("Posición de la leyenda", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Lateral", "Debajo").forEach { option ->
                    if (legendSide == option) Button(onClick = { legendSide = option }) { Text(option) }
                    else OutlinedButton(onClick = { legendSide = option }) { Text(option) }
                }
            }
            Text("Texto de la leyenda (puedes editar cada función)", color = Color.White, style = MaterialTheme.typography.titleMedium)
            LegendField("P", labelP) { labelP = it }
            LegendField("F", labelF) { labelF = it }
            LegendField("Q", labelQ) { labelQ = it }
            LegendField("W", labelW) { labelW = it }
            LegendField("E", labelE) { labelE = it }
            LegendField("Z", labelZ) { labelZ = it }
            LegendField("X", labelX) { labelX = it }
            LegendField("R", labelR) { labelR = it }
            LegendField("U", labelU) { labelU = it }
            LegendField("I", labelI) { labelI = it }
            LegendField("O", labelO) { labelO = it }
        }

        Text("Apariencia", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (horizontal) Button(onClick = { horizontal = true }) { Text("Horizontal") }
            else OutlinedButton(onClick = { horizontal = true }) { Text("Horizontal") }
            if (!horizontal) Button(onClick = { horizontal = false }) { Text("Vertical") }
            else OutlinedButton(onClick = { horizontal = false }) { Text("Vertical") }
        }
        Text("Tamaño: ${(keySize * 100).toInt()}%", color = Color.White)
        Slider(value = keySize, onValueChange = { keySize = it }, valueRange = 0.6f..1.6f)
        Text("Opacidad: ${(opacity * 100).toInt()}%", color = Color.White)
        Slider(value = opacity, onValueChange = { opacity = it }, valueRange = 0.25f..1f)
        Text("Desaparición: ${exitMs.toInt()} ms", color = Color.White)
        Slider(value = exitMs, onValueChange = { exitMs = it }, valueRange = 0f..1000f)

        Text("Salida", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text("Las teclas solo se dibujarán en la composición del vídeo; esta pantalla es el editor.", color = Color(0xFFADB4C0), style = MaterialTheme.typography.bodySmall)

        Button(
            onClick = {
                prefs.edit()
                    .putBoolean("enabled", enabled)
                    .putBoolean("show_legend", showLegend)
                    .putString("legend_side", legendSide)
                    .putBoolean("horizontal", horizontal)
                    .putBoolean("recording", includeRecording)
                    .putBoolean("stream", includeStream)
                    .putFloat("key_size", keySize)
                    .putFloat("opacity", opacity)
                    .putFloat("exit_ms", exitMs)
                    .putString("label_p", labelP).putString("label_f", labelF)
                    .putString("label_q", labelQ).putString("label_w", labelW).putString("label_e", labelE)
                    .putString("label_z", labelZ).putString("label_x", labelX).putString("label_r", labelR)
                    .putString("label_u", labelU).putString("label_i", labelI).putString("label_o", labelO)
                    .apply()
                (context as? ComponentActivity)?.finish()
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Guardar configuración") }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun KeyTile(letter: String) {
    val color = keyPalette[letter] ?: Color.Gray
    Surface(color = color, shape = RoundedCornerShape(8.dp), modifier = Modifier.size(42.dp)) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Text(letter, color = Color.White, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LegendField(key: String, value: String, onChange: (String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyTile(key)
        OutlinedTextField(value = value, onValueChange = onChange, modifier = Modifier.weight(1f), singleLine = true)
    }
}
