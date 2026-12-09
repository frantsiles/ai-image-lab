# 0005 — big-LaMa como segundo modelo de borrado

- **Estado:** aceptada
- **Fecha:** 2026-12-08

## Contexto

Con MI-GAN (ADR 0004), borrar un objeto grande (un carro de ~1100x500 px en una foto de 4000 px)
dejó un relleno con piezas inventadas: trozos de carro, una calavera, una placa. El hueco ocupa casi la
mitad de lo que ve el modelo y el contexto son otros carros; un modelo de 16 MB no da para más.

## Decisión

1. **Agregar big-LaMa** (Suvorov et al., WACV 2022, Places2, Apache-2.0) como segundo modelo de borrado,
   sin quitar MI-GAN: el laboratorio está para comparar. El editor tiene un selector de modelo.
2. **Archivo:** `big_lama_gpu_fp16.tflite` de `AtlasPilotPuppy1/big-lama-gpu-litert` (104 MB). Es una
   conversión de la comunidad, no oficial: los pesos son los originales y solo se reescribieron las 36
   unidades de Fourier como multiplicaciones de matrices para que todo el grafo corra en GPU. La ficha
   publica el script de conversión y el SHA-256, que **Gradle verifica al descargar** (`DownloadModelTask.sha256`).
3. **Tensores** (verificados leyendo el .tflite): entradas NCHW `image [1,3,512,512]` RGB en [0,1] y
   `mask [1,1,512,512]` con 1 = rellenar; salida NCHW `[1,3,512,512]` en [0,255]. La zona a rellenar se
   pasa en negro para que el modelo no pueda copiar lo que se borra.
4. **Una sola herramienta de inpainting** (`InpaintingTool`) parametrizada por `InpaintingModel`:
   el recorte de contexto, el escalado y la composición son comunes; cada modelo solo define cómo arma
   sus tensores y cómo lee la salida. `LiteRtModelRunner` acepta ahora varias entradas.
5. **Borde suave al pegar** (para los dos modelos): la máscara se extiende hacia afuera con un degradado
   (1 % del lado de la zona, mínimo 2 px). Dentro de la marca el relleno se pega entero.
6. **Medición propia por herramienta:** `ImageTool.benchmarkConfig()` reemplaza a `benchmarkInputSize`.
   big-LaMa se mide con 1 calentamiento y 3 corridas.

## Consecuencias

- Medición en el Note 20 Ultra (Exynos 990, debug), imagen de 1024 px con un círculo de 1/3 del lado:

  | Modelo | GPU | CPU |
  |---|---|---|
  | MI-GAN | ~143 ms | ~1,4 s |
  | big-LaMa | ~794 ms | ~14,0 s |

  En GPU, big-LaMa es usable de forma interactiva; en CPU no.
- Comparación en fotos reales (GPU, misma marca):

  | Caso | big-LaMa | MI-GAN |
  |---|---|---|
  | Fecha impresa sobre brazo y camisa | 854 ms. Reconstruye el brazo; rastro tenue en la pared | 208 ms. Mancha oscura sobre el brazo |
  | Celular sobre encimera de granito | 890 ms. Desaparece sin rastro | — |
  | Bolsa de regalo grande junto a una persona | 911 ms. Continúa vestido, pared y encimera; algo borroso pero coherente | 255 ms. Inventa una figura sin sentido |

  **LaMa queda como modelo predeterminado** del editor (`EditorConfig.eraseModelPreference`); MI-GAN
  se mantiene como opción rápida y para comparar.
- El APK pasó de ~175 MB a ~296 MB. Limitarlo a `arm64-v8a` ya no es opcional si se quiere instalar
  en más equipos; queda como tarea aparte.
- Depender de una conversión de un tercero es un riesgo: si el archivo cambia, la compilación falla por
  el SHA-256 en vez de empaquetar otro modelo sin avisar.
