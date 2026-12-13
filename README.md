# GD Dual app

Aplicación Android personal para grabar Geometry Dash Dual con el menor impacto posible en el rendimiento y gestionar retransmisiones.

## Estado actual — 0.1.0

Esta primera base incluye:
- Proyecto Android nativo en Kotlin.
- Interfaz principal ligera con Jetpack Compose.
- Acceso a YouTube Studio mediante WebView basado en Chromium.
- Acceso al panel de creador de Twitch mediante WebView.
- Permisos declarados para las futuras funciones de cámara, micrófono, captura y No molestar.

Todavía no incluye el motor de grabación, el launcher personalizado, la composición de cámara ni Smart Audio Cleaner. El botón de grabación permanece desactivado hasta implementar y probar esas funciones.

## Requisitos

- Android Studio compatible con Android Gradle Plugin 8.13.2.
- JDK 17.
- Android SDK 36.

Abre el repositorio en Android Studio y deja que Gradle sincronice el proyecto.

## Nota sobre retransmisiones

WebView usa Chromium, pero no equivale a Chrome de escritorio. La compatibilidad de YouTube Studio y Twitch con la captura y transmisión de una fuente de pantalla desde Android debe validarse en el dispositivo. Esta base integra sus paneles web; no afirma que la emisión de vídeo ya funcione.

## Licencia

GPL-3.0. Consulta el archivo LICENSE.
