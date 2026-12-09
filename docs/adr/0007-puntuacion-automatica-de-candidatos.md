# 0007 — Puntuación automática de candidatos de borrado

- **Estado:** aceptada (experimental)
- **Fecha:** 2026-12-08

## Contexto

El orquestador (ADR 0006) genera varios candidatos y el usuario elige. Queremos ordenarlos solos y medir
si el orden coincide con lo que elige una persona. No hay respuesta correcta: no existe la foto sin el
objeto, así que solo se pueden usar señales indirectas.

## Decisión

1. **Contrato `ImageEmbedder`** e implementación con MobileNet-V3 Small (MediaPipe Image Embedder,
   1024 dimensiones, 4,1 MB, Apache 2.0), en CPU para no competir por la GPU con el borrado.
2. **`CandidateScorer`** combina cinco señales de 0 a 1 con pesos configurables (`RemovalConfig.scoreWeights`):

   | Señal | Peso | Qué mide |
   |---|---|---|
   | Coherencia local | 45 % | Cada bloque del relleno frente a los píxeles más cercanos justo fuera de la marca |
   | Reaparición | 20 % | Castigo si el relleno se parece al objeto más de lo que el objeto se parecía a su entorno |
   | Entorno | 15 % | Embedding del relleno frente a franjas pegadas a la marca |
   | Textura | 15 % | Detalle (bordes) dentro frente a fuera: castiga rellenos lisos |
   | Costura | 5 % | Salto de luminancia en el borde de la marca |

3. **Empate honesto:** si los dos primeros están a menos de 3 puntos, no se recomienda ninguno.
4. **Duplicados:** si un candidato sale igual a otro (diferencia media < 1 de 255), se descarta.
5. El registro de elecciones guarda puntajes y recomendada; el laboratorio muestra el porcentaje de acierto.

## Lo que se aprendió (iteraciones en el Note 20)

- **Versión 1** (color global, costura, textura, reaparición como premio, entorno con zonas del tamaño del
  objeto): en un pastel grande frente a una persona, **recomendó MI-GAN, el peor**. Color y entorno daban
  el mismo valor a todos (comparaban con el torso de la persona); la costura siempre 100 (el borde suave la
  anula); y la reaparición **premiaba lo raro**: la mancha de MI-GAN no se parecía al pastel.
- **Versión 2** (esta): ya no recomienda MI-GAN; declara empate. Pero **todavía no distingue entre los
  buenos**: MI-GAN dejó una mancha negra al borde de la encimera, junto al chaleco oscuro, y la coherencia
  local no la ve porque es coherente con su vecino inmediato. Detectar "un objeto negro sobre una encimera"
  requiere entender la escena, no solo píxeles.
- **Con objetos grandes, contexto ×2 y ×3 dan imágenes idénticas** (ambos llegan a la foto entera).
  De ahí la detección de duplicados.
- La máscara inteligente dejaba huecos en partes oscuras del objeto (chorreados de chocolate) y el
  borrado los conservaba como "fantasmas". Se corrigió con cierre morfológico y relleno de huecos
  (`MaskGeometry.close` y `fillHoles`).

## Consecuencias

- Las métricas de píxeles sirven como **filtro de errores gruesos y detector de empates**, no como juez fino.
- Próximos pasos posibles: ajustar los pesos con las elecciones registradas (hace falta reunir datos),
  y probar un modelo de visión local como juez semántico (Gemma 3n; requiere aceptar su licencia).
