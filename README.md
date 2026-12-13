# GD Dual app

Aplicación Android personal para grabar Geometry Dash Dual con el menor impacto posible en el rendimiento y gestionar retransmisiones.

## Estado actual — 0.2.4

### Implementado
- Proyecto Android nativo en Kotlin y Jetpack Compose.
- Interfaz principal ligera.
- Navegador integrado basado en Android WebView (Chromium).
- Navegación superior limitada a YouTube Studio, Google, Gmail, cuentas de Google y Twitch.
- Bloqueo de destinos web externos y de ventanas emergentes.
- Cookies habilitadas para permitir los flujos de inicio de sesión.
- Launcher alternativo de Android, seleccionable como aplicación de inicio predeterminada.
- Selección de una imagen personal como fondo del launcher, con permiso persistente de lectura.
- Selector de aplicaciones instaladas y lista de aplicaciones permitidas persistida localmente.
- Accesos directos en el launcher para abrir las aplicaciones seleccionadas.
- Captura de pantalla mediante MediaProjection.
- Servicio foreground dedicado para mantener la captura mientras se cambia a otra aplicación.
- Codificación de vídeo H.264 mediante MediaRecorder.
- Salida MP4 en la carpeta privada de la aplicación: `Android/data/com.sfj3861.gddualapp/files/Movies/Recordings`.
- Resolución de captura limitada a un máximo de 1920 píxeles en el lado largo para contener el consumo de recursos.
- Botones para iniciar y detener la grabación.
- Captura opcional de cámara mediante CameraX, seleccionable entre frontal y trasera.
- Solicitud del permiso de cámara en tiempo de ejecución.
- Grabación de cámara en un segundo archivo MP4, independiente del vídeo de pantalla, con el mismo identificador temporal.
- Grabación opcional del micrófono en un tercer archivo M4A (AAC), independiente de la pantalla y la cámara.
- Procesamiento de audio Android NoiseSuppressor y AcousticEchoCanceler cuando el dispositivo los ofrece y permite asociarlos a la sesión.
- Reconocimiento de voz en español mediante el servicio de reconocimiento de Android, con preferencia por procesamiento sin conexión cuando esté disponible.

### Launcher alternativo
La actividad `LauncherActivity` declara los intents HOME y DEFAULT. Desde el propio launcher se puede abrir el selector de inicio de Android con «Elegir como launcher predeterminado». El usuario puede elegir una imagen de fondo y marcar qué aplicaciones aparecen como accesos directos.

Esta lista blanca controla únicamente las aplicaciones mostradas y lanzadas desde el launcher de GD Dual app. **No es un modo quiosco ni bloquea el acceso a otras aplicaciones desde notificaciones, ajustes, recientes u otras rutas de Android.** Para volver al escritorio anterior, se puede cambiar la aplicación de inicio predeterminada desde los ajustes de Android.

### Destinos permitidos en el navegador
- YouTube Studio: `studio.youtube.com`.
- Google y autenticación/cuentas: dominios de `google.com`.
- Gmail: `gmail.com` y `mail.google.com`.
- Twitch: dominios de `twitch.tv`.

El filtro se aplica a la navegación principal del navegador. Los sitios permitidos todavía pueden cargar recursos técnicos de terceros (por ejemplo, imágenes, fuentes o scripts) necesarios para funcionar; esto no equivale a un cortafuegos de red que bloquee todas las conexiones secundarias.

### Micrófono, reducción de ruido y reconocimiento de voz
El micrófono se captura en un archivo `GDDual_Microphone_*.m4a` separado. La aplicación intenta activar los efectos nativos NoiseSuppressor y AcousticEchoCanceler si el dispositivo los declara disponibles. Su calidad y disponibilidad dependen del fabricante, la ruta de audio y la implementación Android; no se garantiza eliminar todo el ruido ni cancelar por completo el sonido del juego.

El botón «Reconocer voz (español)» usa la API SpeechRecognizer de Android y muestra el texto reconocido dentro de la aplicación. Se solicita preferencia por reconocimiento sin conexión, pero el servicio instalado puede ignorarla o necesitar conexión. El reconocimiento se ejecuta por separado: no se ofrece simultáneamente con la grabación del micrófono, porque el servicio de reconocimiento también necesita acceder al micrófono.

El procesamiento avanzado Smart Audio Cleaner, que usaría el audio interno del juego como referencia para reducir específicamente ese sonido en la voz, todavía no está implementado.

### Cámara: alcance de esta fase
La cámara se inicia junto con la captura de pantalla y se guarda como un archivo independiente llamado `GDDual_Camera_*.mp4`. No se mezcla todavía con el vídeo del juego, no hay vista previa flotante y todavía no se puede ajustar su tamaño, posición ni opacidad. La cámara no captura audio en esta fase; el micrófono se graba mediante una pista independiente. La composición picture-in-picture se implementará posteriormente mediante una superficie de composición GPU.

### Limitaciones de esta fase
- La captura actual es de pantalla completa. La selección y el recorte de una región requieren la siguiente etapa de composición GPU (OpenGL/EGL).
- El vídeo principal de pantalla sigue siendo silencioso; el micrófono ya se guarda en una pista M4A independiente. La captura del audio interno del juego sigue pendiente.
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
