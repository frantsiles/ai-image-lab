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
| `core/image` | Abrir, ajustar, recortar, rotar y guardar imágenes |
| `core/ai` | Contrato `ImageTool`, registro de herramientas, info del equipo y medición de tiempos |
| `feature/editor` | Pantalla del editor |
| `feature/lab` | Pantalla del laboratorio y herramienta de referencia en CPU |
| `ai/mediapipe` | Herramientas con MediaPipe: quitar fondo y ajustar la marca al objeto (CPU y GPU) |
| `ai/litert` | Herramientas con LiteRT: mejorar resolución ×4 y borrar objetos con MI-GAN o big-LaMa (CPU y GPU) |
| `ai/orchestration` | Orquestador de borrado: máscara inteligente, varios candidatos, puntuación automática y registro de elecciones |
| `buildSrc` | Tarea de Gradle que descarga los modelos |

Las decisiones de arquitectura están en [docs/adr/](docs/adr/).

## Compilar e instalar

```bash
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Si hay varios equipos conectados, agrega `-s <serial>` a `adb` (lista con `adb devices`).

## Agregar una herramienta de IA

1. Implementar `ImageTool` (en `core/ai`) con el runtime que corresponda.
2. Registrarla en un módulo de Hilt con `@Binds @IntoSet`.
3. Aparece sola en el laboratorio, lista para medir.

## Entorno

- Android SDK en `~/Android/Sdk` (platform 34, build-tools 34 y 36)
- El Java del sistema es solo JRE. Gradle corre con JDK 21 (`gradle/gradle-daemon-jvm.properties`) y lo descarga solo si falta.
