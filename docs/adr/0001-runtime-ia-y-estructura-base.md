# 0001 — Runtime de IA y estructura base del proyecto

- **Estado:** aceptada
- **Fecha:** 2026-12-08

## Contexto

La app es un laboratorio para editar y generar imágenes con IA que corre en el teléfono, sin servidores.
Los equipos de prueba son:

| Equipo | SoC | GPU | RAM | Android |
|---|---|---|---|---|
| Galaxy Note 20 Ultra (SM-N985F) | Exynos 990 | Mali-G77 MP11 | 8 GB | 13 |
| Honor 90 (REA-NX9) | Snapdragon 7 Gen 1 Accelerated (SM7450) | Adreno 644 | 12 GB | 14 (MagicOS) |

El NPU del Exynos 990 no es accesible de forma práctica: NNAPI está obsoleta desde Android 15 y Samsung
no ofrece un SDK público. El Honor 90 tiene NPU Hexagon, pero apostar a él dejaría fuera al otro equipo.

## Decisión

1. **Runtime principal: LiteRT (TensorFlow Lite) con delegado GPU**, más MediaPipe Tasks para lo que ya
   resuelve (segmentación). Funciona igual en Mali y Adreno, que es lo que permite comparar los dos equipos.
2. **Motores intercambiables.** Toda herramienta de IA implementa el contrato `ImageTool` de `:core:ai`
   y declara su backend (`CPU`, `GPU`, `NPU`). ONNX Runtime o MNN se podrán sumar después como otra
   implementación sin tocar las pantallas.
3. **Pantalla de laboratorio desde el día uno**, con información del equipo y medición de tiempos por herramienta.
4. **Orden:** editor básico → quitar fondo → borrar objetos / mejorar resolución → generación de imágenes.
5. **Stack:** Kotlin, Jetpack Compose, Hilt, MVI ligero con `StateFlow`. `minSdk 33` (ambos equipos tienen
   Android 13), `compileSdk`/`targetSdk 36`.

## Módulos

```
:app                    composición, navegación, raíz de Hilt
:core:designsystem      tema Compose
:core:image             decodificar, ajustar, recortar, rotar y guardar imágenes
:core:ai                contrato ImageTool, registro de herramientas, info del equipo, medición
:feature:editor         pantalla del editor
:feature:lab            pantalla del laboratorio y herramienta de referencia (CPU)
:ai:<runtime>           herramientas de IA de cada runtime (p. ej. :ai:mediapipe, ver ADR 0002)
```

## Consecuencias

- `:core:image` usa `android.graphics.Bitmap` directamente en vez de un búfer de píxeles propio.
  Es una concesión consciente frente a Clean Architecture pura: el editor y todos los runtimes de IA
  trabajan con `Bitmap`, y abstraerlo costaría copias de memoria sin beneficio real en un laboratorio.
  La lógica sin dependencias de Android (matriz de color, geometría del recorte, estadísticas) se mantiene
  en funciones puras con pruebas unitarias en JVM.
- Generar imágenes (Stable Diffusion) será lento en estos equipos y justo de memoria con 8 GB.
  Se evaluará en su propia ADR cuando llegue esa fase.
