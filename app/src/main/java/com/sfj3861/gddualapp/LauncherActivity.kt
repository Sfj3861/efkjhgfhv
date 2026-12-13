package com.sfj3861.gddualapp

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private data class LauncherApp(val packageName: String, val label: String)

class LauncherActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                LauncherHome(
                    onLaunchApp = { packageName ->
                        packageManager.getLaunchIntentForPackage(packageName)?.let { startActivity(it) }
                    },
                    onChooseAsHome = {
                        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    }
                )
            }
        }
    }
}

@Composable
private fun LauncherHome(
    onLaunchApp: (String) -> Unit,
    onChooseAsHome: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("launcher_preferences", Context.MODE_PRIVATE)
    }
    var wallpaperUri by remember {
        mutableStateOf(prefs.getString("wallpaper_uri", null)?.let(Uri::parse))
    }
    var allowedPackages by remember {
        mutableStateOf(prefs.getStringSet("allowed_packages", emptySet())?.toSet() ?: emptySet())
    }
    var showAppPicker by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Some document providers do not grant persistable access.
            }
            wallpaperUri = uri
            prefs.edit().putString("wallpaper_uri", uri.toString()).apply()
        }
    }

    val installedApps = remember {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            context.packageManager.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(launcherIntent, 0)
        }
        resolved.mapNotNull { info ->
            val activityInfo = info.activityInfo ?: return@mapNotNull null
            val packageName = activityInfo.packageName
            LauncherApp(packageName, info.loadLabel(context.packageManager).toString())
        }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }

    val visibleApps = installedApps.filter { it.packageName in allowedPackages }

    Box(Modifier.fillMaxSize().background(Color(0xFF101216))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { viewContext ->
                ImageView(viewContext).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(android.graphics.Color.rgb(16, 18, 22))
                }
            },
            update = { imageView ->
                if (wallpaperUri != null) {
                    try {
                        imageView.setImageURI(wallpaperUri)
                    } catch (_: Exception) {
                        imageView.setImageDrawable(null)
                    }
                } else {
                    imageView.setImageDrawable(null)
                }
            }
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            verticalArrangement = Arrangement.Bottom
        ) {
            Text(
                "GD Dual launcher",
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                if (visibleApps.isEmpty()) "Añade las aplicaciones que quieras tener disponibles."
                else "Aplicaciones permitidas",
                color = Color.White
            )
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                color = Color(0xDD151922),
                shape = MaterialTheme.shapes.large
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleApps.forEach { app ->
                        OutlinedButton(
                            onClick = { onLaunchApp(app.packageName) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(app.label, color = Color.White)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { imagePicker.launch(arrayOf("image/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Fondo")
                        }
                        OutlinedButton(
                            onClick = { showAppPicker = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Aplicaciones")
                        }
                    }
                    OutlinedButton(
                        onClick = onChooseAsHome,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Elegir como launcher predeterminado")
                    }
                    Text(
                        "Este es un launcher alternativo. No bloquea aplicaciones abiertas desde otras partes de Android.",
                        color = Color(0xFFB7C0CE),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    if (showAppPicker) {
        var selection by remember(allowedPackages) { mutableStateOf(allowedPackages) }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Aplicaciones permitidas") },
            text = {
                LazyColumn(Modifier.heightIn(max = 440.dp)) {
                    items(installedApps, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = app.packageName in selection,
                                onCheckedChange = { checked ->
                                    selection = if (checked) selection + app.packageName
                                    else selection - app.packageName
                                }
                            )
                            Text(app.label, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    allowedPackages = selection
                    prefs.edit().putStringSet("allowed_packages", selection.toSet()).apply()
                    showAppPicker = false
                }) { Text("Guardar") }
            },
            dismissButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("Cancelar") }
            }
        )
    }
}
