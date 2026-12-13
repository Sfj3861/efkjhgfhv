package com.sfj3861.gddualapp

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView

private enum class AppPage { HOME, YOUTUBE, TWITCH }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize(), color = Color(0xFF101216)) {
                    GdDualApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GdDualApp() {
    var page by remember { mutableStateOf(AppPage.HOME) }
    var browserUrl by remember { mutableStateOf("https://studio.youtube.com/") }
    var browserTitle by remember { mutableStateOf("YouTube Studio") }
    var webView by remember { mutableStateOf<WebView?>(null) }

    BackHandler(enabled = page != AppPage.HOME || webView?.canGoBack() == true) {
        if (page != AppPage.HOME && webView?.canGoBack() == true) webView?.goBack()
        else page = AppPage.HOME
    }

    Scaffold(
        containerColor = Color(0xFF101216),
        topBar = {
            CenterAlignedTopAppBar(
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
                onOpenYouTube = {
                    browserTitle = "YouTube Studio"
                    browserUrl = "https://studio.youtube.com/"
                    page = AppPage.YOUTUBE
                },
                onOpenTwitch = {
                    browserTitle = "Twitch"
                    browserUrl = "https://dashboard.twitch.tv/"
                    page = AppPage.TWITCH
                }
            )
            AppPage.YOUTUBE, AppPage.TWITCH -> BrowserScreen(
                modifier = Modifier.padding(padding),
                initialUrl = browserUrl,
                onWebViewReady = { webView = it }
            )
        }
    }
}

@Composable
private fun HomeScreen(
    modifier: Modifier = Modifier,
    onOpenYouTube: () -> Unit,
    onOpenTwitch: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("Centro de control", color = Color.White, style = MaterialTheme.typography.headlineSmall)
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
                    Icon(Icons.Default.Videocam, contentDescription = null, tint = Color(0xFF8AB4F8))
                    Text("Grabación", color = Color.White, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "El motor de captura se implementará en la siguiente fase. Esta versión prepara la aplicación y sus plataformas web.",
                    color = Color(0xFFADB4C0),
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = {}, enabled = false) {
                    Icon(Icons.Default.Videocam, contentDescription = null)
                    Text("  GRABAR — próximamente")
                }
            }
        }
        Text("Plataformas", color = Color.White, style = MaterialTheme.typography.titleMedium)
        PlatformButton("YouTube Studio", "Gestionar canal y retransmisiones", onOpenYouTube)
        PlatformButton("Twitch", "Abrir el panel del creador", onOpenTwitch)
        Spacer(Modifier.weight(1f))
        Text("Versión 0.1.0 · Interfaz inicial", color = Color(0xFF687180), style = MaterialTheme.typography.labelSmall)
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
    onWebViewReady: (WebView) -> Unit
) {
    val context = LocalContext.current
    val view = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadsImagesAutomatically = true
            settings.mediaPlaybackRequiresUserGesture = true
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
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
    AndroidView(
        modifier = modifier.fillMaxSize().background(Color.White),
        factory = { view },
        update = { current -> if (current.url != initialUrl) current.loadUrl(initialUrl) }
    )
}
