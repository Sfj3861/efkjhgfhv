package com.sfj3861.gddualapp

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.net.Uri
import android.view.View
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.viewinterop.AndroidView

private enum class AppPage { HOME, YOUTUBE, TWITCH, DISCORD }

private object BrowserAllowlist {
    private val hosts = setOf(
        "youtube.com", "youtube-nocookie.com", "youtubei.googleapis.com", "google.com",
        "google.es", "gstatic.com", "googleusercontent.com", "ytimg.com", "googleapis.com",
        "twitch.tv", "ttvnw.net", "twitchcdn.net", "jtvnw.net", "amazonaws.com",
        "discord.com", "discord.gg", "discordapp.com", "discordapp.net", "discord.media"
    )
    fun allows(uri: Uri): Boolean {
        if (uri.scheme?.lowercase() != "https") return false
        val host = uri.host?.lowercase()?.trimEnd('.') ?: return false
        return hosts.any { host == it || host.endsWith(".$it") }
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppDisplayMode.apply(this)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101216)) {
                    GdDualApp()
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) AppDisplayMode.apply(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GdDualApp() {
    val context = LocalContext.current
    var page by remember { mutableStateOf(AppPage.HOME) }
    var browserUrl by remember { mutableStateOf("https://studio.youtube.com/") }
    var browserTitle by remember { mutableStateOf("Navegador") }
    val displayPrefs = remember { context.getSharedPreferences(AppDisplayMode.PREFS, Context.MODE_PRIVATE) }
    var immersiveMode by remember { mutableStateOf(displayPrefs.getBoolean(AppDisplayMode.KEY_IMMERSIVE, false)) }
    LaunchedEffect(immersiveMode) {
        displayPrefs.edit().putBoolean(AppDisplayMode.KEY_IMMERSIVE, immersiveMode).apply()
        (context as? Activity)?.let { AppDisplayMode.apply(it, immersiveMode) }
    }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var isRecording by remember { mutableStateOf(false) }
    var cameraEnabled by remember { mutableStateOf(false) }
    var useFrontCamera by remember { mutableStateOf(true) }
    var microphoneEnabled by remember { mutableStateOf(false) }
    var recognizedSpeech by remember { mutableStateOf("") }
    var speechListening by remember { mutableStateOf(false) }
    val speechRecognizer = remember(context) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        ) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        } else {
            SpeechRecognizer.createSpeechRecognizer(context)
        }
    }
    val speechIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
    }

    DisposableEffect(speechRecognizer) {
        speechRecognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { speechListening = true }
            override fun onBeginningOfSpeech() { speechListening = true }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { speechListening = false }
            override fun onError(error: Int) { speechListening = false }
            override fun onResults(results: Bundle?) {
                speechListening = false
                recognizedSpeech = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                if (!partial.isNullOrBlank()) recognizedSpeech = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose {
            speechRecognizer.cancel()
            speechRecognizer.destroy()
        }
    }

    val capturePermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val serviceIntent = Intent(context, CaptureService::class.java).apply {
                action = CaptureService.ACTION_START
                putExtra(CaptureService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(CaptureService.EXTRA_RESULT_DATA, data)
                putExtra(CaptureService.EXTRA_ENABLE_CAMERA, cameraEnabled)
                putExtra(CaptureService.EXTRA_FRONT_CAMERA, useFrontCamera)
                putExtra(CaptureService.EXTRA_ENABLE_MICROPHONE, microphoneEnabled)
            }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(serviceIntent)
            } else {
                context.startService(serviceIntent)
            }
            isRecording = true
        }
    }

    val microphonePermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            capturePermission.launch(manager.createScreenCaptureIntent())
        }
    }

    val speechPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) speechRecognizer.startListening(speechIntent)
    }

    val cameraPermission = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (microphoneEnabled && context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
            } else {
                val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                capturePermission.launch(manager.createScreenCaptureIntent())
            }
        }
    }

    BackHandler(enabled = page != AppPage.HOME || webView?.canGoBack() == true) {
        if (page != AppPage.HOME && webView?.canGoBack() == true) webView?.goBack()
        else page = AppPage.HOME
    }

    Scaffold(
        containerColor = Color(0xFF101216),
        topBar = {
            if (!(page != AppPage.HOME && immersiveMode)) CenterAlignedTopAppBar(
                title = {
                    Text(if (page == AppPage.HOME) "GD Dual app" else browserTitle, color = Color.White)
                },
                navigationIcon = {
                    if (page != AppPage.HOME) {
                        IconButton(onClick = { page = AppPage.HOME }) {
                            Icon(Icons.Default.ArrowBack, contentDescription = "Volver", tint = Color.White)
                        }
                    }
                },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = Color(0xFF171A20))
            )
        }
    ) { padding ->
        when (page) {
            AppPage.HOME -> HomeScreen(
                modifier = Modifier.padding(padding),
                isRecording = isRecording,
                cameraEnabled = cameraEnabled,
                useFrontCamera = useFrontCamera,
                microphoneEnabled = microphoneEnabled,
                recognizedSpeech = recognizedSpeech,
                speechListening = speechListening,
                immersiveMode = immersiveMode,
                onImmersiveModeChange = { immersiveMode = it },
                onMicrophoneEnabledChange = { microphoneEnabled = it },
                onRecognizeSpeech = {
                    if (speechListening) {
                        speechRecognizer.stopListening()
                    } else if (!isRecording) {
                        if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            speechRecognizer.startListening(speechIntent)
                        } else {
                            speechPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                        }
                    }
                },
                onCameraEnabledChange = { cameraEnabled = it },
                onCameraFacingChange = { useFrontCamera = it },
                onStartCapture = {
                    if (cameraEnabled && context.checkSelfPermission(android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        cameraPermission.launch(android.Manifest.permission.CAMERA)
                    } else if (microphoneEnabled && context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        microphonePermission.launch(android.Manifest.permission.RECORD_AUDIO)
                    } else {
                        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        capturePermission.launch(manager.createScreenCaptureIntent())
                    }
                },
                onStopCapture = {
                    context.startService(Intent(context, CaptureService::class.java).apply {
                        action = CaptureService.ACTION_STOP
                    })
                    isRecording = false
                },
                onOpenLiveStudio = { context.startActivity(Intent(context, LiveStreamActivity::class.java)) },
                onOpenKeyOverlay = { context.startActivity(Intent(context, KeyOverlayActivity::class.java)) },
                onOpenPulseMonitor = { context.startActivity(Intent(context, PulseMonitorActivity::class.java)) },
                onOpenYouTube = {
                    immersiveMode = false
                    browserTitle = "YouTube Studio"
                    browserUrl = "https://studio.youtube.com/"
                    page = AppPage.YOUTUBE
                },
                onOpenTwitch = {
                    immersiveMode = false
                    browserTitle = "Twitch"
                    browserUrl = "https://dashboard.twitch.tv/"
                    page = AppPage.TWITCH
                },
                onOpenDiscord = {
                    immersiveMode = false
                    browserTitle = "Discord"
                    browserUrl = "https://discord.com/app"
                    page = AppPage.DISCORD
                }
            )
            AppPage.YOUTUBE, AppPage.TWITCH, AppPage.DISCORD -> BrowserScreen(
                modifier = Modifier.padding(padding),
                initialUrl = browserUrl,
                onWebViewReady = { webView = it },
                immersiveMode = immersiveMode,
                onImmersiveModeChange = { immersiveMode = it }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    isRecording: Boolean,
    cameraEnabled: Boolean,
    useFrontCamera: Boolean,
    microphoneEnabled: Boolean,
    recognizedSpeech: String,
    speechListening: Boolean,
    immersiveMode: Boolean,
    onImmersiveModeChange: (Boolean) -> Unit,
    onMicrophoneEnabledChange: (Boolean) -> Unit,
    onRecognizeSpeech: () -> Unit,
    onCameraEnabledChange: (Boolean) -> Unit,
    onCameraFacingChange: (Boolean) -> Unit,
    onStartCapture: () -> Unit,
    onStopCapture: () -> Unit,
    onOpenLiveStudio: () -> Unit,
    onOpenKeyOverlay: () -> Unit,
    onOpenPulseMonitor: () -> Unit,
    onOpenYouTube: () -> Unit,
    onOpenTwitch: () -> Unit,
    onOpenDiscord: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.gd_dual_logo),
            contentDescription = "Logo de GD Dual app",
            modifier = Modifier.fillMaxWidth().height(190.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Centro de control", color = Color.White, style = MaterialTheme.typography.headlineSmall)
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Inmersivo", color = Color(0xFFADB4C0), style = MaterialTheme.typography.labelMedium)
                Switch(checked = immersiveMode, onCheckedChange = onImmersiveModeChange)
            }
        }
        Text("Navegación de la app", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(
            "Accesos directos a las herramientas internas. Usa Atrás para regresar al centro de control.",
            color = Color(0xFFADB4C0),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "Herramientas para grabar Geometry Dash Dual y preparar tus directos.",
            color = Color(0xFFADB4C0),
            style = MaterialTheme.typography.bodyMedium
        )
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2028)),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        if (isRecording) Icons.Default.Stop else Icons.Default.Videocam,
                        contentDescription = null,
                        tint = if (isRecording) Color(0xFFFF7777) else Color(0xFF8AB4F8)
                    )
                    Text("Motor de captura", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    if (isRecording) "Captura de pantalla activa. El vídeo se está guardando en la carpeta privada de la aplicación."
                    else "Captura de pantalla mediante MediaProjection y codificación H.264 por hardware.",
                    color = Color(0xFFADB4C0),
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = if (isRecording) onStopCapture else onStartCapture,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = isRecording || !speechListening
                ) {
                    Icon(
                        if (isRecording) Icons.Default.Stop else Icons.Default.Videocam,
                        contentDescription = null
                    )
                    Text(if (isRecording) "  DETENER Y GUARDAR" else "  GRABAR PANTALLA")
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Cámara adicional", color = Color.White)
                        Text(
                            if (cameraEnabled) "Se guardará en un MP4 independiente."
                            else "Desactivada",
                            color = Color(0xFFADB4C0),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(checked = cameraEnabled, onCheckedChange = onCameraEnabledChange, enabled = !isRecording)
                }
                if (cameraEnabled) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onCameraFacingChange(true) },
                            modifier = Modifier.weight(1f),
                            enabled = !useFrontCamera && !isRecording
                        ) { Text("Frontal") }
                        OutlinedButton(
                            onClick = { onCameraFacingChange(false) },
                            modifier = Modifier.weight(1f),
                            enabled = useFrontCamera && !isRecording
                        ) { Text("Trasera") }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Micrófono independiente", color = Color.White)
                        Text(
                            if (microphoneEnabled) "Audio AAC separado con reducción de ruido disponible."
                            else "Desactivado",
                            color = Color(0xFFADB4C0),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = microphoneEnabled,
                        onCheckedChange = onMicrophoneEnabledChange,
                        enabled = !isRecording
                    )
                }
                OutlinedButton(
                    onClick = onRecognizeSpeech,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isRecording
                ) {
                    Text(if (speechListening) "Detener reconocimiento" else "Reconocer voz (español)")
                }
                if (speechListening) Text("Escuchando…", color = Color(0xFF8AB4F8), style = MaterialTheme.typography.bodySmall)
                if (recognizedSpeech.isNotBlank()) {
                    Text("Texto reconocido: $recognizedSpeech", color = Color.White, style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    "La cámara y el micrófono se guardan por separado. La reducción de ruido depende del soporte del dispositivo. El reconocimiento usa el servicio de voz de Android y se ejecuta por separado de la grabación.",
                    color = Color(0xFF778292),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        Button(onClick = onOpenLiveStudio, modifier = Modifier.fillMaxWidth()) {
            Text("ESTUDIO DE DIRECTOS · 1080p / 60 FPS")
        }
        OutlinedButton(onClick = onOpenKeyOverlay, modifier = Modifier.fillMaxWidth()) {
            Text("KEYOVERLAY · TECLAS Y LEYENDA")
        }
        OutlinedButton(onClick = onOpenPulseMonitor, modifier = Modifier.fillMaxWidth()) {
            Text("PULSÓMETRO · CONEXIÓN BLUETOOTH")
        }
        Text("Plataformas", color = Color.White, style = MaterialTheme.typography.titleMedium)
        PlatformButton("YouTube Studio", "Gestionar canal y retransmisiones", onOpenYouTube)
        PlatformButton("Twitch", "Abrir el panel del creador", onOpenTwitch)
        PlatformButton("Discord", "Servidores, mensajes y canales", onOpenDiscord)
        Spacer(Modifier.weight(1f))
        Text("Versión 0.3.0 · Motor de streaming", color = Color(0xFF687180), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PlatformButton(title: String, subtitle: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(title, color = Color.White)
            Text(subtitle, color = Color(0xFFADB4C0), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun BrowserScreen(
    modifier: Modifier = Modifier,
    initialUrl: String,
    onWebViewReady: (WebView) -> Unit,
    immersiveMode: Boolean,
    onImmersiveModeChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(initialUrl) }
    val view = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.setSupportMultipleWindows(true)
            settings.javaScriptCanOpenWindowsAutomatically = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            settings.userAgentString = settings.userAgentString.replace("; wv", "").replace("Version/4.0 ", "")
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(
                    view: WebView,
                    request: WebResourceRequest
                ): Boolean {
                    return !BrowserAllowlist.allows(request.url)
                }

                @Suppress("DEPRECATION")
                override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean {
                    return !BrowserAllowlist.allows(Uri.parse(url))
                }
            }

            webChromeClient = object : WebChromeClient() {
                // Keep pop-ups in the current browser context.
                override fun onCreateWindow(
                    view: WebView?,
                    isDialog: Boolean,
                    isUserGesture: Boolean,
                    resultMsg: android.os.Message?
                ): Boolean = false
            }
        }
    }

    DisposableEffect(view) {
        onWebViewReady(view)
        onDispose {
            view.stopLoading()
            view.onPause()
            view.destroy()
        }
    }

    LaunchedEffect(initialUrl) {
        if (BrowserAllowlist.allows(Uri.parse(initialUrl))) {
            view.loadUrl(initialUrl)
        }
    }

    LaunchedEffect(immersiveMode) {
        val activity = context as? Activity
        val decor = activity?.window?.decorView ?: return@LaunchedEffect
        decor.systemUiVisibility = if (immersiveMode) {
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        } else View.SYSTEM_UI_FLAG_VISIBLE
    }

    Column(modifier = modifier.fillMaxSize().background(Color(0xFF101216))) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedButton(onClick = { if (view.canGoBack()) view.goBack() }, enabled = view.canGoBack()) { Text("‹") }
            OutlinedButton(onClick = { if (view.canGoForward()) view.goForward() }, enabled = view.canGoForward()) { Text("›") }
            OutlinedButton(onClick = { view.reload() }) { Text("↻") }
            OutlinedButton(onClick = { onImmersiveModeChange(!immersiveMode) }) {
                Text(if (immersiveMode) "Salir" else "Inmersivo")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text("Dirección o búsqueda") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    val raw = address.trim()
                    val target = when {
                        raw.startsWith("https://") || raw.startsWith("http://") -> raw
                        raw.contains(".") && !raw.contains(" ") -> "https://$raw"
                        else -> "https://www.google.com/search?q=" + Uri.encode(raw)
                    }
                    if (BrowserAllowlist.allows(Uri.parse(target))) view.loadUrl(target)
                })
            )
            Button(onClick = {
                val raw = address.trim()
                val target = when {
                    raw.startsWith("https://") || raw.startsWith("http://") -> raw
                    raw.contains(".") && !raw.contains(" ") -> "https://$raw"
                    else -> "https://www.google.com/search?q=" + Uri.encode(raw)
                }
                if (BrowserAllowlist.allows(Uri.parse(target))) view.loadUrl(target)
            }) { Text("Ir") }
        }
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth().background(Color.White),
            factory = { view },
            update = { web -> web.url?.let { address = it } }
        )
    }
}
