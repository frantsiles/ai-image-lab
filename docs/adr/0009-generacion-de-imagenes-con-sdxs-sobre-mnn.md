# 0009 — Generación de imágenes con SDXS-512 sobre MNN

- **Estado:** aceptada (experimental)
- **Fecha:** 2026-12-08

## Contexto

Falta la última pieza del laboratorio: generar imágenes a partir de texto, en el teléfono.
El Note 20 (Exynos 990, Mali-G77, 8 GB, unos 2,8 GB libres) no tiene un NPU utilizable, así que todo
pasa por CPU o GPU.

Opciones revisadas:

| Opción | Por qué no (o sí) |
|---|---|
| MediaPipe Image Generator | Obsoleto, sin mantenimiento. |
| Qualcomm AI Hub / QNN (Local Dream) | Solo NPU Snapdragon: deja fuera el Note 20. |
| LiteRT con un pipeline propio | No hay modelos de difusión listos para LiteRT que corran en Mali. |
| **MNN (Alibaba)** | Mantenido, CPU con fp16/int8 y OpenCL; trae un motor de Stable Diffusion y hay modelos convertidos. |

## Lo que se probó en el Note 20

1. **Stable Diffusion 1.5 oficial de MNN (8 bits), motor `diffusion` de MNN, 20 pasos.**
   - Variante «gpu» en OpenCL: 14,5 s por paso (7,5 min en total) y la imagen salió como ruido.
   - Variante «general»: **el teléfono se reinició dos veces**, en CPU y en GPU, cargando el modelo.
   - Conclusión: SD 1.5 completo no es viable en este equipo.
2. **SDXS-512 DreamShaper** (destilado a un paso, UNet de 0,32 B parámetros, decodificador TAESD),
   ya convertido a MNN por un tercero (pesos fp16, se ejecuta en fp32 y sin la fusión de *transformers*
   de MNN, que según su ficha cambia la imagen). Demo en C++ con la API de módulos:

   | Backend | Total | UNet | Pico de memoria |
   |---|---|---|---|
   | CPU, 4 hilos | 60 s | 48 s | 4,1 GB |
   | **CPU, 4 hilos, `WINOGRAD_MEMORY_LEVEL = 0`** | **15,7 s** | **8,5 s** | **2,9 GB** |
   | GPU OpenCL (fp32, con caché de ajuste) | 72 s | 56 s | 2,9 GB |

   Sin la convolución Winograd de MNN la UNet es 6 veces más rápida y usa 1,2 GB menos.
   En la app: **13,8 s en CPU** y 65 s en GPU para 512×512.

## Decisión

1. **Runtime MNN 3.6.2, compilado desde el código** por la tarea `:ai:mnn:buildMnn` (etiqueta y commit
   fijos), con el NDK r29 y CMake 3.31.6 del SDK. Solo arm64-v8a. El resultado queda en `.mnn/`, fuera de
   `build/`, para que `clean` no obligue a recompilar (unos 4 minutos).
2. **Puente JNI genérico y mínimo** (`mnn_jni.cpp`): crear runtime, cargar un módulo, ejecutarlo y liberar.
   El pipeline va en Kotlin y se prueba en JVM:
   - `ClipTokenizer`: BPE de CLIP armado solo desde `merges.txt`; da los mismos ids que el original.
   - `OneStepDiffusion`: ᾱ del scheduler, ruido con semilla y x0 = (xₜ − √(1−ᾱ)·ε)/√ᾱ.
3. **Contrato nuevo `ImageGenerator`** en `:core:ai`, aparte de `ImageTool` porque no recibe imagen.
   `SdxsGenerator` se registra para CPU y GPU. Cada modelo se carga y se libera en su etapa: el pico es
   el de la UNet sola y no queda memoria ocupada entre generaciones (cuesta unos 3,5 s de carga).
4. **El modelo no va en el APK** (880 MB): `./gradlew :ai:mnn:pushSdxs` lo baja a `models/`, verifica cada
   SHA-256 y lo copia con `adb push` a los archivos externos de la app. La app sigue sin permiso de internet.
5. **Pantalla `:feature:generate`**: descripción, semilla (aleatoria o fija), tamaño 384/512, backend,
   tiempos por etapa, guardar en la galería y «Editar» (pasa la imagen al editor por `SharedImageInbox`).
   CPU es el backend inicial (`GenerateConfig.backendPreference`).

## Honor 90 (2026-12-09)

Snapdragon 7 Gen 1 (SM7450), Adreno 644, 12 GB (unos 6 GB libres), Android 14 (MagicOS).

| SDXS 512×512 (en la app) | Total | UNet |
|---|---|---|
| CPU | 17,4 s | 13,0 s |
| GPU OpenCL, primera vez (ajuste de kernels) | 62,1 s | 42,1 s |
| GPU OpenCL, con caché | 21,3 s | 14,8 s |

La imagen es idéntica en CPU y GPU con la misma semilla. En el Adreno la GPU queda casi a la par de la CPU,
a diferencia del Mali del Note 20 (4 a 5 veces más lenta). CPU sigue siendo el backend inicial.

En MagicOS la carpeta que crea `adb push` dentro de `Android/data/<paquete>/files` queda como `shell` con
permisos 2770 y la app no puede entrar («Falta el modelo»). `PushModelTask` ahora hace `chmod -R a+rX`.

Resto de herramientas en el laboratorio del Honor 90 (mediana):

| Herramienta | CPU | GPU |
|---|---|---|
| Borrar objetos, big-LaMa (1024 px) | 25,6 s | 1,05 s |
| Borrar objetos, MI-GAN (1024 px) | 2,24 s | 0,28 s |
| Mejorar resolución ×4, Real-ESRGAN (256 → 1024 px) | 15,3 s | 1,37 s |
| Quitar fondo, Selfie Segmenter (1024 px) | 38 ms | falla (ver ADR 0002) |
| Referencia: matriz de color (Skia) | 12,6 ms | — |

## Consecuencias

- El tokenizador de MNN para SD exige `tokenizer.mtok`; al usar la API de módulos con un tokenizador
  propio no hace falta, ni tampoco compilar el motor `diffusion` ni el de LLM.
- SDXS en un paso produce errores típicos (p. ej. colas o patas de más) y no tiene filtro de contenido.
  Su licencia (CreativeML Open RAIL++-M) trae restricciones de uso que hay que respetar (ver `models/README.md`).
- El APK crece 6 MB (libMNN.so + libmnn_jni.so).
- Pendiente: medir en el Honor 90 (Adreno 644, posible NPU Hexagon por QNN), probar SDXS con pesos int8
  (la mitad de memoria) y modelos de 2 a 4 pasos (LCM) para mejor calidad.
