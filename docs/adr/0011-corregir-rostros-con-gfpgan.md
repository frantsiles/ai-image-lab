# 0011 — Corregir rostros con GFPGAN sobre LiteRT

- **Estado:** aceptada (experimental)
- **Fecha:** 2026-12-09

## Contexto

Las imágenes que genera SDXS ([ADR 0009](0009-generacion-de-imagenes-con-sdxs-sobre-mnn.md)) suelen
traer caras deformes, sobre todo cuando son chicas: ojos desparejos, boca corrida. Se busca una
herramienta del editor que encuentre los rostros y los rehaga, en el teléfono y sin tocar el resto.

Opciones revisadas:

| Modelo | Por qué no (o sí) |
|---|---|
| CodeFormer | Buena calidad, pero licencia S-Lab solo para uso no comercial. |
| GPEN | Licencia sin aclarar en las copias publicadas. |
| **GFPGAN v1.4** | Apache-2.0. [litert-community](https://huggingface.co/litert-community/GFPGAN-v1.4-LiteRT) lo publica convertido a LiteRT (fp16, entra completo en GPU) junto con el detector YuNet. LiteRT ya está en la app. |

## Decisión

1. **Nueva tarea `ToolTask.FACE_RESTORATION`** («Corregir rostros» en el panel de IA del editor) y
   **`FaceRestorationTool`** en `:ai:litert`, registrada para GPU y CPU como las demás.
2. **Flujo**, en el mismo orden que el de GFPGAN original (facexlib):
   1. **YuNet** (256 KB, siempre en CPU) busca las caras en la imagen reducida a 640 px y da 5 puntos
      por cara: ojos, nariz y comisuras. Se decodifica en Kotlin (`YuNetDecoder`), igual que
      `FaceDetectorYN` de OpenCV: puntaje √(clase·objeto), cajas por escala y supresión de solapadas.
   2. Cada cara se **alinea** con una similitud de mínimos cuadrados a la plantilla FFHQ de 512 px.
      Fuera de la imagen se repite el borde. Si la cara es mucho más grande que 512 px, primero se
      reduce a la mitad las veces necesarias, para que el filtrado bilineal no deje bordes dentados.
   3. **GFPGAN** rehace el recorte: RGB NCHW en [-1, 1].
   4. El recorte se **pega de vuelta** con la transformación inversa y un borde difuminado (10 % del
      recorte, con smoothstep). Si la imagen tenía transparencia, se conserva su alfa.
3. **El modelo no va en el APK** (431 MB): `./gradlew :ai:litert:pushGfpgan` lo baja a
   `models/gfpgan-v1.4/` desde un commit fijo, verifica los SHA-256 y lo copia al teléfono.
   `LiteRtModelRunner` ahora carga modelos desde un archivo además de assets.
4. **Las 12 salidas de YuNet se piden por nombre** (`output_0` … `output_11`), porque en la firma del
   modelo aparecen en orden alfabético (`output_0`, `output_1`, `output_10`…).
   `LiteRtModelRunner.Session.runNamed` crea los búferes por nombre.
5. Si no hay caras, la herramienta devuelve `ToolError.NothingDetected("rostros")` y el editor lo avisa.
6. **Segunda pasada para los ojos** (`EyeRefinement`, activada por defecto con
   `FaceRestorationConfig.eyePass`). Ver la sección siguiente.

## Segunda pasada para los ojos (2026-12-09)

Con una pasada la cara mejora mucho, pero los ojos siguen desparejos: GFPGAN respeta la forma que trae la
imagen, y si un ojo entra redondo y el otro angosto, los limpia y los deja así. Se probó con la heroína
(512 px, cara de unos 80 px), mirando los píxeles guardados:

| Variante | Ojos |
|---|---|
| Una pasada | Más limpios, pero uno redondo y el otro angosto. |
| Dos pasadas seguidas | Casi igual; algo más suaves. |
| Mejorar resolución ×4 y después rostros | Más nítidos, con la misma asimetría: no es un problema de resolución. |
| Segunda pasada con **solo los ojos** desenfocados | Ojos borrosos, como maquillaje ahumado: con el resto nítido, GFPGAN toma el desenfoque como parte de la cara. |
| **Segunda pasada con la cara entera desenfocada**, tomando solo los ojos | **Ojos parejos y naturales**, sin cortes visibles. |

Lo que funcionó: tras la primera pasada, la cara restaurada se desenfoca entera (caja separable ×3,
radio 8 % de la distancia entre ojos), GFPGAN la rearma desde lo que aprendió y de ese resultado se
toman solo dos elipses alrededor de los ojos (35 % × 22 % de esa distancia, con un borde difuminado
del 12 %), ubicadas donde caen los puntos de YuNet tras alinear.

Cuesta una ejecución más de GFPGAN por cara:

| Equipo | GPU | CPU |
|---|---|---|
| Note 20 | 1,9 s (2,0 s la primera vez) | 26,4 s |
| Honor 90 | 1,6 s (1,9 s la primera vez) | 33,5 s |

## Mediciones

Heroína generada con SDXS (512×512, una cara de unos 80 px), en el editor, con una sola pasada (sin la
de los ojos; con ella, ver la tabla de arriba):

| Equipo | GPU (LiteRT OpenCL) | CPU (XNNPACK) |
|---|---|---|
| Note 20 (Mali-G77) | 1,0 s (1,2 s la primera vez) | 12,7 s |
| Honor 90 (Adreno 644) | 0,85 s | 16,9 s |

- En los dos GPU entran las 641 operaciones de GFPGAN y la imagen sale bien (en el Mali, MNN daba
  imágenes rotas; LiteRT no).
- Resultado: los ojos quedan parejos y la nariz y la boca definidas; el resto de la imagen no cambia.

## Consecuencias

- El GPU es el backend preferido: más de 10 veces más rápido.
- GFPGAN trabaja a 512 px. En caras chicas la mejora se ve al reducirla de vuelta; con caras grandes,
  el resultado se amplía y queda algo más suave que la foto. Para caras chicas conviene primero
  «Mejorar resolución ×4».
- GFPGAN tiende a dar caras «de foto» aunque la imagen sea un dibujo, y puede cambiar algo el parecido.
- El laboratorio mide con una imagen sintética sin caras: ahí la herramienta informa que no encontró
  rostros, en vez de tiempos.
- La pasada de ojos cambia la mirada respecto del original (color del iris, forma del párpado): prioriza
  ojos creíbles sobre parecido.
- Queda abierto: elegir qué cara corregir con el pincel, un control de intensidad en la pantalla (hoy
  `FaceRestorationConfig.strength`), poder apagar la pasada de ojos desde la pantalla y corregir otras
  partes, como las manos, con inpainting guiado.
