# 0006 — Orquestador de borrado: máscara inteligente y varios candidatos

- **Estado:** aceptada (fase 1)
- **Fecha:** 2026-12-08

## Contexto

Borrar objetos funcionaba con un solo intento y una marca a mano (ADR 0004 y 0005). Dos problemas:
la marca casi nunca sigue el contorno del objeto (deja bordes o sombra, o se come el fondo), y un solo
resultado no deja elegir. Como laboratorio, interesa orquestar varios modelos y medir qué funciona.

Dos límites condicionan el diseño:

- **LaMa y MI-GAN son deterministas:** la misma entrada da el mismo resultado. Las variantes se obtienen
  cambiando la entrada (contexto, espejo, modelo), no con semillas.
- **No aceptan texto.** El contexto de la escena no se les puede "decir"; se usa para preparar la entrada
  y, más adelante, para juzgar resultados. El relleno guiado por texto requiere difusión (fase de generación).

## Decisión

1. **Módulo `:ai:orchestration`**, que solo depende de contratos de `core:ai` (no de MediaPipe ni LiteRT).
   `ObjectRemovalOrchestrator` coordina máscara inteligente, candidatos y registro de elecciones.
2. **Máscara inteligente** con MagicTouch v2 (MediaPipe Interactive Segmenter, `interactive_segmentation.task`,
   30,5 MB, Apache 2.0) a través del contrato nuevo `MaskRefiner`, con trazos positivos y negativos.
   - **Primer intento fallido:** pasar los trazos tal cual como "esto es el objeto" hizo que, en una marca
     holgada sobre un pastel, el modelo eligiera la encimera (la superficie con más puntos).
   - **Solución:** tres intentos — trazos + anillo de puntos "esto no" alrededor de la marca; centro de la
     marca + anillo; solo trazos — y gana el de mayor coincidencia (IoU) con lo pintado. El resultado se
     recorta a lo pintado con 1 % de holgura (nunca se extiende a lo no marcado) y luego se dilata un poco
     para incluir borde y sombra. Si la mejor coincidencia baja de 0,15, se rechaza y se avisa.
   - MagicTouch codifica la foto una vez (`setImage`) y los intentos solo repiten el decodificador.
3. **Candidatos:** plan configurable (`RemovalConfig.plan`), por defecto 5 recetas: LaMa con contexto ×2,
   ×3 y ×1,5, LaMa ×2 espejado y MI-GAN ×2. `ToolParams.contextScale` permite variar el contexto por llamada.
   Se emiten a medida que terminan; de cada uno se guarda solo la zona que cambió, no la foto entera.
4. **Elección manual** en el editor (miniaturas y vista previa) y **registro** en
   `files/lab/erase_choices.jsonl` (recetas, tiempos y elegido). Es la base para comprobar, en la fase 2,
   si una puntuación automática coincide con lo que elige una persona.

## Consecuencias

- Prueba en el Note 20 (GPU), pastel sobre encimera de granito con personas detrás:
  - Máscara inteligente: ganó "trazos" con 66 % de coincidencia; sigue el contorno del pastel con plato,
    velas y decoración, sin la encimera.
  - Candidatos: ~0,8–0,9 s cada uno con LaMa. LaMa ×2 y ×2 espejado: limpios (continúan chaleco, camisa y
    granito). LaMa ×1,5: mancha oscura en el chaleco (poco contexto). LaMa ×3: granito más borroso.
    MI-GAN: inventa una franja oscura sobre la encimera.
- El relleno queda algo más borroso que el resto de la foto: la zona se reduce a 512 px y se vuelve a
  ampliar. Un refinamiento a alta resolución es candidato para una fase siguiente.
- Fase 2 prevista: puntuación automática (reaparición del objeto, coherencia con el entorno, costura) y
  comparación con las elecciones registradas.
