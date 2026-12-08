# 0003 — Superresolución ×4 con Real-ESRGAN sobre LiteRT

- **Estado:** aceptada
- **Fecha:** 2026-12-08

## Contexto

Segunda herramienta de IA del laboratorio. MediaPipe no tiene una tarea de superresolución, así que es
la primera herramienta sobre LiteRT directamente, el runtime principal elegido en la ADR 0001.

## Decisión

1. **Modelo:** Real-ESRGAN General x4v3 en TFLite float, exportado por Qualcomm AI Hub (v0.68.0,
   4,7 MB, 1,2 M parámetros, BSD-3 como el Real-ESRGAN original). Entrada RGB float [0,1] de 128x128,
   salida de 512x512. Gradle descarga el .zip y extrae el .tflite (`downloadRealEsrgan` en `ai/litert`).
2. **Runtime:** LiteRT 2.4.1 con la API `CompiledModel`, en un módulo propio `:ai:litert`. El acelerador
   GPU viene de `litert-gpu` (OpenCL/OpenGL). Se crea con `disableAutoFallbackToCpu()`: si la GPU no
   puede ejecutar el modelo, la herramienta GPU falla en vez de medir en CPU sin avisar.
3. **Teselas:** la entrada es fija, así que la imagen se procesa en teselas de 128 px con 16 px de
   solapamiento (`TilePlanner`). Cada tesela aporta solo su zona central y el corte cae en la mitad del
   solapamiento, para que no se vean costuras. Fuera de la imagen se repite el borde.
4. **Límite de entrada:** 1024 px por lado (salida de hasta 4096 px, ~64 MB). Más grande devuelve
   `ToolError.InputTooLarge` y el editor pide recortar o reducir antes.
5. **Transparencia:** el modelo solo usa RGB. Si la entrada tenía alfa, se restaura escalando el alfa
   original con filtrado bilineal.
6. **Laboratorio:** la herramienta se mide con una imagen de 256 px (`ImageTool.benchmarkInputSize`),
   porque a 1024 px una sola corrida en CPU tardaría más de un minuto.
7. **Editor:** las acciones de IA se agrupan en un panel "IA" en lugar de un botón por herramienta.

## Consecuencias

- **Kotlin pasó de 2.2.10 a 2.4.21 (y KSP a 2.3.15):** LiteRT 2.4.1 está compilado con metadatos de
  Kotlin 2.4, que el compilador 2.2 no puede leer.
- La descarga de modelos se movió a `buildSrc/DownloadModelTask.kt`, compartida por todos los módulos `:ai:*`.
- Medición en el Note 20 Ultra (Exynos 990, versión debug), imagen de 256 px = 9 teselas:
  GPU ~0,8 s y CPU ~8,3 s. Una imagen de 1024 px son ~100 teselas: ~9 s en GPU.
- El APK creció a ~175 MB: LiteRT y su acelerador GPU suman librerías nativas para varias ABIs.
