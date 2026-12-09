# 0010 — Pesos int8 para SDXS

- **Estado:** aceptada (experimental)
- **Fecha:** 2026-12-09

## Contexto

SDXS-512 ([ADR 0009](0009-generacion-de-imagenes-con-sdxs-sobre-mnn.md)) usa unos 2,9 GB en el pico de la
UNet. El Note 20 tiene unos 2,8 GB libres, así que la generación queda al límite de memoria. MNN puede guardar
los pesos en int8 y, en CPU, hacer las multiplicaciones en int8. Nadie publica SDXS en int8 para MNN.

## Cómo se obtuvo el modelo int8

`MNNConvert -f MNN --weightQuantBits 8` toma el modelo fp16 y cuantiza los pesos. Hicieron falta dos
parches sobre MNN 3.6.2, guardados en `ai/mnn/patches/`:

1. **`0001-converter-sin-strict-ansi.patch`:** el `CMakeLists.txt` de MNN agrega `-D__STRICT_ANSI__` en
   Linux. Con GCC 16 eso choca con `__int128` en libstdc++ y el conversor no compila.
2. **`0002-converter-recuantizar-pesos-fp16.patch`:** el conversor no toca las capas que ya traen pesos
   comprimidos, y el modelo publicado los guarda en fp16 (`quanParameter` tipo 3). El parche los pasa a
   float antes de cuantizar. Sin él, el archivo «int8» sale igual de grande que el fp16.

Resultado: el codificador de texto baja de 247 a 162 MB y la UNet de 632 a 318 MB. El decodificador TAESD
(2,4 MB) se deja como está.

## Mediciones

Demo en C++ con el mismo `libMNN.so` y la misma configuración que la app: fp32, memoria baja,
`WINOGRAD_MEMORY_LEVEL = 0`, 4 hilos. Imagen de 512×512, semilla 7,
*«a red vintage car parked on a cobblestone street, photo»*.

| Equipo y backend | fp16: total / UNet / pico | int8: total / UNet / pico |
|---|---|---|
| Note 20, CPU | 11,2 s / 5,3 s / 2,8 GB | **5,4 s / 2,0 s / 1,1 GB** |
| Note 20, GPU (con caché) | 65 s en la app | 22,1 s / — / 0,9 GB |
| Honor 90, CPU | 16,2 s / 9,1 s / 2,9 GB | **6,7 s / 2,4 s / 1,2 GB** |
| Honor 90, GPU (con caché) | 21,3 s en la app | 15,4 s / 9,8 s / 1,1 GB |

En la app (CPU, 512×512, semilla 7, tiempos con la carga de cada modelo):

| Equipo y pesos | Total | Texto | UNet | Decodificar |
|---|---|---|---|---|
| Note 20, **int8** | **5,8 s** | 1,1 s | 3,3 s | 1,4 s |
| Note 20, fp16 | 11,4 s | 1,6 s | 8,4 s | 1,4 s |
| Honor 90, **int8** | **7,3 s** | 0,9 s | 3,9 s | 2,5 s |
| Honor 90, fp16 | 19,1 s | 1,8 s | 14,8 s | 2,4 s |

Con int8, los dos equipos dan la misma imagen también en la app.

- La primera ejecución en GPU tarda 140 a 160 s, mientras ajusta los kernels; después usa la caché.
- **Calidad:** int8 en CPU da la misma escena con cambios en detalles finos (PSNR 18,7 dB frente a fp16).
  En CPU, MNN también cuantiza las activaciones al vuelo; en GPU solo los pesos, y ahí la imagen queda
  más cerca de la fp16 (25,8 dB). Con int8 en CPU, el Note 20 y el Honor 90 dan la misma imagen.
- Con int8, el decodificador (unos 2,3 s en CPU) pasa a ser un tercio del tiempo.

## Decisión

1. **Gradle genera el modelo int8 a partir del fp16**, en la computadora:
   - `:ai:mnn:buildMnnConverter` baja el mismo código de MNN que usa la app (en otra carpeta de `.mnn/`),
     aplica los parches y compila `MNNConvert` con el compilador del sistema y el CMake del SDK.
   - `:ai:mnn:quantizeSdxs` cuantiza el texto y la UNet en `models/sdxs-512-dreamshaper-int8/` y copia
     el resto (decodificador, `merges.txt` y la licencia).
   - `:ai:mnn:pushSdxsInt8` lo copia al teléfono.
2. **Las dos versiones conviven en la app.** `SdxsConfig.variants` define la carpeta de cada una y se
   registra un generador por versión y backend. `ImageGenerator` gana el campo `variant`.
3. **int8 es la versión inicial** (`GenerateConfig.variantPreference`). La pantalla deja elegir los pesos
   y el backend; al cambiar de generador se libera el anterior.
4. La caché de OpenCL va aparte para cada versión (`mnn/sdxs-<versión>-opencl.cache`).

## Consecuencias

- La generación usa 1,1 a 1,2 GB en vez de 2,9 GB y tarda menos de la mitad en CPU.
- Los detalles finos cambian respecto de fp16; para comparar, la versión fp16 sigue disponible.
- El conversor solo se compiló en Linux con GCC 16. En otro sistema los parches pueden no hacer falta
  o no alcanzar.
- Si MNN publica una versión que acepte recuantizar pesos fp16, el parche 0002 sobra.
- Se puede probar int4 (`--weightQuantBits 4`) y cuantizar también el decodificador.
