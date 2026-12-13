# GD Dual app

Aplicación Android personal para grabar Geometry Dash Dual con el menor impacto posible en el rendimiento y gestionar retransmisiones.

## Estado actual — 0.2.1

### Implementado
- Proyecto Android nativo en Kotlin y Jetpack Compose.
- Interfaz principal ligera.
- Navegador integrado basado en Android WebView (Chromium).
- Navegación superior limitada a YouTube Studio, Google, Gmail, cuentas de Google y Twitch.
- Bloqueo de destinos web externos y de ventanas emergentes.
- Cookies habilitadas para permitir los flujos de inicio de sesión.
- Captura de pantalla mediante MediaProjection.
- Servicio foreground dedicado para mantener la captura mientras se cambia a otra aplicación.
- Codificación de vídeo H.264 mediante MediaRecorder.
- Salida MP4 en la carpeta privada de la aplicación: `Android/data/com.sfj3861.gddualapp/files/Movies/Recordings`.
- Resolución de captura limitada a un máximo de 1920 píxeles en el lado largo para contener el consumo de recursos.
- Botones para iniciar y detener la grabación.

### Destinos permitidos en el navegador
- YouTube Studio: `studio.youtube.com`.
- Google y autenticación/cuentas: dominios de `google.com`.
- Gmail: `gmail.com` y `mail.google.com`.
- Twitch: dominios de `twitch.tv`.

El filtro se aplica a la navegación principal del navegador. Los sitios permitidos todavía pueden cargar recursos técnicos de terceros (por ejemplo, imágenes, fuentes o scripts) necesarios para funcionar; esto no equivale a un cortafuegos de red que bloquee todas las conexiones secundarias.

### Limitaciones de esta fase
- La captura actual es de pantalla completa. La selección y el recorte de una región requieren la siguiente etapa de composición GPU (OpenGL/EGL).
- Esta fase graba vídeo sin audio. El micrófono y el audio interno se añadirán como pistas independientes, tal como está previsto en el diseño.
- El botón de grabación solicita el permiso de captura de Android cada vez que se inicia una nueva sesión.
- La compatibilidad del tamaño y la tasa de fotogramas depende del codificador del dispositivo.
- No se ha verificado todavía una compilación APK ni el rendimiento real en el dispositivo.

## Requisitos

- Android Studio compatible con Android Gradle Plugin 8.13.2.
- JDK 17.
- Android SDK 36.

Abre el repositorio en Android Studio y deja que Gradle sincronice el proyecto.

## Nota sobre retransmisiones

WebView usa Chromium, pero no equivale a Chrome de escritorio. La compatibilidad de YouTube Studio y Twitch con la captura y transmisión de una fuente de pantalla desde Android debe validarse en el dispositivo. Esta base integra sus paneles web; no afirma que la emisión de vídeo ya funcione.

## Licencia

GPL-3.0. Consulta el archivo LICENSE.
