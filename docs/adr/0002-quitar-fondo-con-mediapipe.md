# 0002 — Quitar fondo con MediaPipe Selfie Segmenter

- **Estado:** aceptada
- **Fecha:** 2026-12-08

## Contexto

Es la primera herramienta de IA del laboratorio (ver ADR 0001). Tiene que funcionar en los dos equipos
de prueba y poder medirse en CPU y en GPU.

## Decisión

1. **Modelo:** `selfie_segmenter.tflite` de MediaPipe (float16, ~250 KB, Apache 2.0). Segmenta personas
   a 256x256. No sirve para objetos o mascotas; eso quedará para un modelo general más adelante.
2. **Runtime:** MediaPipe Tasks Vision 1.3.0 (`ImageSegmenter`), en un módulo propio `:ai:mediapipe`.
3. **Dos herramientas registradas**, una por backend (GPU y CPU), para compararlas en el laboratorio.
   El editor prueba los backends en el orden de `EditorConfig.backendPreference` y usa el primero disponible.
   NPU no se registra todavía: ningún equipo tiene un NPU usable desde MediaPipe y un fallo nativo cerraría la app.
4. **El modelo se descarga en la compilación** (`downloadSelfieSegmenter` en `ai/mediapipe/build.gradle.kts`)
   y se empaqueta en assets sin comprimir. No se versiona en git.
5. **Recorte:** la confianza del modelo pasa a alfa con una curva suave entre dos umbrales
   (`BackgroundRemovalConfig`, por defecto 0,3 y 0,7). Al modelo se le pasa una copia de la imagen de 1024 px
   como máximo, y la máscara resultante se escala con filtrado bilineal al componer.
6. **Exportación:** si la imagen tiene transparencia se guarda como PNG; si no, como JPEG.

## Consecuencias

- Cada herramienta usa su propio hilo: el delegado GPU queda atado al hilo que lo creó.
- `MPImage.close()` recicla el Bitmap que envuelve. Nunca se cierra un `MPImage` construido sobre
  un Bitmap ajeno: con la imagen del editor provocaba un SIGSEGV nativo en la siguiente inferencia.
- El APK crece por las librerías nativas de MediaPipe (incluye 4 ABIs). Si molesta, se puede limitar a
  `arm64-v8a`, que es lo que usan los dos equipos.
- La imagen sintética del laboratorio no tiene personas, así que la vista previa del resultado sale
  transparente. Los tiempos sí son representativos.
- **Honor 90 (Adreno 644), MediaPipe 1.3.0:** la segmentación en GPU falla siempre. La máscara de
  confianza llega en media precisión y MediaPipe la lee como float32 (`Expected buffer size 2097152 got:
  4194304`). En modo IMAGE se veía como un desfase de timestamps (`Packet timestamp mismatch`) y el error
  salía de nuevo en `close()`, cerrando la app. Desde 2026-12-09:
  - La herramienta usa el modo VIDEO con timestamps propios y crecientes; el error real queda a la vista.
  - Un fallo en GPU al procesar se informa como `BackendUnavailable`, y el editor pasa al siguiente
    backend (CPU, 38 ms en el Honor).
  - Las tareas de MediaPipe se cierran con `closeQuietly`: un error del grafo al liberar ya no tumba la app.
