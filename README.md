# AI Image Lab

Laboratorio de una app Android para **editar y generar imágenes con IA que corre en el propio dispositivo** (sin servidores).

## Objetivo

- Editor de imágenes con retoques asistidos por IA local (p. ej. quitar fondo, borrar objetos, mejorar resolución, filtros de estilo).
- Generación de imágenes a partir de texto con modelos locales.
- Es un laboratorio: la idea es probar modelos y runtimes, medir rendimiento en el teléfono y comparar resultados.

## Estructura

| Carpeta | Contenido |
|---|---|
| `docs/` | Notas del proyecto e investigación |
| `docs/adr/` | Decisiones de arquitectura (una por archivo) |
| `models/` | Modelos descargados para pruebas locales (no se suben a git) |
| `app/` | Composición, navegación y raíz de Hilt |
| `core/designsystem` | Tema de Compose |
| `core/image` | Abrir, ajustar, recortar, rotar y guardar imágenes; fotos recientes y fotos compartidas |
| `core/ai` | Contrato `ImageTool`, registro de herramientas, info del equipo y medición de tiempos |
| `feature/editor` | Pantalla del editor |
| `feature/generate` | Pantalla de generación de imágenes |
| `feature/lab` | Pantalla del laboratorio y herramienta de referencia en CPU |
| `ai/mediapipe` | Herramientas con MediaPipe: quitar fondo y ajustar la marca al objeto (CPU y GPU) |
| `ai/litert` | Herramientas con LiteRT: mejorar resolución ×4, borrar objetos con MI-GAN o big-LaMa y corregir rostros con GFPGAN (CPU y GPU) |
| `ai/mnn` | Generar imágenes a partir de texto con SDXS-512 sobre MNN (pesos int8 o fp16, CPU y GPU); compila MNN y su conversor desde el código |
| `ai/orchestration` | Orquestador de borrado: máscara inteligente, varios candidatos, puntuación automática y registro de elecciones |
| `buildSrc` | Tareas de Gradle: descargar, cuantizar y copiar modelos; compilar MNN |

Las decisiones de arquitectura están en [docs/adr/](docs/adr/).

## Compilar e instalar

```bash
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Si hay varios equipos conectados, agrega `-s <serial>` a `adb` (lista con `adb devices`).

## Generar imágenes

1. Copia el modelo al teléfono (solo la primera vez). La versión int8 (480 MB) es la que usa la app al
   empezar; Gradle la genera a partir de la fp16 con el conversor de MNN, que compila la primera vez:

   ```bash
   ANDROID_SERIAL=<serial> ./gradlew :ai:mnn:pushSdxsInt8
   ```

   Para comparar con la original (880 MB): `ANDROID_SERIAL=<serial> ./gradlew :ai:mnn:pushSdxs`.

2. En el editor, toca **Generar imagen** (o el pincel de la barra), escribe la descripción en inglés y
   genera. Puedes elegir los pesos (int8 o fp16) y el backend. Muestra el tiempo de cada etapa;
   **Editar** abre la imagen en el editor.

Con int8 en CPU tarda unos 5,5 s en el Note 20 y 7 s en el Honor 90 (512×512); con fp16, el doble.
El conversor se compila con el compilador de la computadora (Linux). Detalle en las ADR
[0009](docs/adr/0009-generacion-de-imagenes-con-sdxs-sobre-mnn.md) y
[0010](docs/adr/0010-pesos-int8-para-sdxs.md).

## Corregir rostros

Rehace las caras deformes o borrosas (típicas de las imágenes generadas) y deja el resto igual.

1. Copia el modelo al teléfono (431 MB; solo la primera vez):

   ```bash
   ANDROID_SERIAL=<serial> ./gradlew :ai:litert:pushGfpgan
   ```

2. En el editor, abre el panel **IA** y toca **Corregir rostros**. Encuentra todas las caras de la
   imagen y corrige cada una; una segunda pasada vuelve a dibujar los ojos para que queden parejos.

Tarda unos 2 s en GPU (Note 20 y Honor 90) y 26 a 34 s en CPU. Con caras muy chicas conviene
primero **Mejorar resolución ×4**. Detalle en la [ADR 0011](docs/adr/0011-corregir-rostros-con-gfpgan.md).

## Abrir fotos rápido

- **Recientes:** las últimas 12 fotos abiertas quedan guardadas en la app. Aparecen bajo "Abrir imagen"
  y, con una foto abierta, en el ícono de historial. Mantén presionada una para quitarla.
- **Compartir:** desde la galería, *Compartir → AI Image Lab* abre la foto en el editor. Si compartes
  varias, se abre la primera y las demás quedan en recientes.

Detalle en la [ADR 0008](docs/adr/0008-fotos-recientes-y-compartir.md).

## Comparar antes y después

El ícono de comparar (barra superior) pone un divisor sobre la imagen: a la izquierda se ve el "antes"
y a la derecha el resultado. Toca o arrastra en cualquier punto de la imagen para mover la línea.

- En la vista previa de **ajustes**, "antes" es la imagen sin ajustar.
- En la lista de **candidatos de borrado**, "antes" es la foto sin el candidato aplicado.
- Fuera de una vista previa se elige entre el **paso anterior** y el **original** (la foto tal como se abrió).
- No está disponible al recortar ni al pintar la zona a borrar, porque esos modos usan gestos sobre la
  imagen, ni cuando la forma cambió (tras recortar o rotar). Tras mejorar la resolución sí, porque la
  forma no cambia.

## Agregar una herramienta de IA

1. Implementar `ImageTool` (en `core/ai`) con el runtime que corresponda.
2. Registrarla en un módulo de Hilt con `@Binds @IntoSet`.
3. Aparece sola en el laboratorio, lista para medir.

## Entorno

- Android SDK en `~/Android/Sdk` (platform 34, build-tools 34 y 36, NDK 29.0.14206865 y CMake 3.31.6 para MNN)
- El Java del sistema es solo JRE. Gradle corre con JDK 21 (`gradle/gradle-daemon-jvm.properties`) y lo descarga solo si falta.
