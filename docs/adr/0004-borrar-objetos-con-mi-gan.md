# 0004 — Borrar objetos con MI-GAN sobre LiteRT

- **Estado:** aceptada
- **Fecha:** 2026-12-08

## Contexto

Tercera herramienta de IA: el usuario pinta sobre un objeto y la app lo borra y rellena el hueco
(inpainting). Necesita un modelo entrenado con escenas generales, no solo caras.

## Opciones evaluadas

| Modelo | Entrenado con | Formato | Tamaño | Licencia | Veredicto |
|---|---|---|---|---|---|
| LaMa-Dilated (Qualcomm AI Hub) | CelebA-HQ (caras) | TFLite | 174 MB | Apache 2.0 | Descartado: solo caras |
| AOT-GAN (Qualcomm AI Hub) | CelebA-HQ (caras) | TFLite | 58 MB | MIT | Descartado: solo caras |
| **MI-GAN 512 Places2** (litert-community) | Places2 (escenas) | TFLite fp16 | 16 MB | MIT | **Elegido** |

## Decisión

1. **Modelo:** MI-GAN 512 Places2 (Picsart AI Research, ICCV 2023), convertido a LiteRT por
   `litert-community` en Hugging Face. Entrada NCHW `[1,4,512,512]` = `concat(máscara − 0,5, rgb · máscara)`
   con rgb en [−1,1] y máscara 1 = conservar, 0 = borrar. Salida `[1,3,512,512]` en [−1,1].
2. **Runtime:** LiteRT 2.4.1 (`CompiledModel`) en `:ai:litert`, igual que la superresolución. El ciclo de
   vida del modelo se extrajo a `LiteRtModelRunner`, que comparten las dos herramientas.
3. **Zona de contexto:** no se reduce la foto entera a 512 px. Se toma un cuadrado alrededor de lo marcado
   (el doble del tamaño de la marca, mínimo 512 px; `InpaintRegion`), se escala a 512, se rellena y el
   resultado se pega de vuelta **solo donde estaba la marca**. Fuera de ella la foto conserva su resolución.
4. **Contrato:** `ImageTool.process` recibe ahora una máscara opcional y las herramientas declaran
   `requiresMask`. El laboratorio genera una máscara de prueba (un círculo centrado).
5. **Editor:** "Borrar objetos" en el panel IA abre un pincel con tamaño ajustable y deshacer trazo.
   Los trazos se guardan en coordenadas normalizadas y se convierten a máscara a la resolución real
   solo al aplicar.
6. **Selector de backend en el editor** (Auto / GPU / CPU): permite comparar el resultado, no solo el
   tiempo, del mismo modelo en distintos backends sobre una foto real.

## Consecuencias

- Medición en el Note 20 Ultra (Exynos 990, debug), imagen de 1024 px con un círculo de 1/3 del lado:
  GPU ~143 ms, CPU ~1,37 s.
- El relleno sale a 512 px y se escala a la zona. Si la marca es muy grande, el relleno se verá más suave
  que el resto de la foto.
- El modelo tiene el contexto de la zona recortada, no de la foto entera: objetos grandes junto a
  estructuras repetitivas (rejas, ventanas) pueden quedar con relleno poco coherente.
- Prueba en una foto de calle (4000 px, GPU): un letrero (254 ms) y un carro estacionado (478 ms)
  se borran bien, con algún artefacto en el relleno. Un poste de luz **no**: los cables siguen visibles y
  terminan donde estaba, y el modelo redibuja un poste. GPU y CPU dan el mismo resultado; se verificó con
  las imágenes intermedias que la máscara y el relleno están alineados. No hay que borrar objetos de los
  que dependen otros que siguen en la foto.
