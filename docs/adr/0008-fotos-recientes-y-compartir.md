# 0008 — Fotos recientes y abrir fotos compartidas desde la galería

- **Estado:** aceptada
- **Fecha:** 2026-12-08

## Contexto

Para probar los modelos se abren las mismas fotos una y otra vez, y pasar por el selector cada vez es lento.
También conviene mandar una foto a la app con **Compartir** desde la galería.

El problema es el permiso de lectura:

- El Photo Picker da un Uri que se puede volver permanente (`takePersistableUriPermission`).
- Lo que llega al compartir desde la galería es un `content://media/...` con permiso **temporal**,
  que no se puede volver permanente y se pierde cuando se cierra la Activity.

## Decisión

1. **Recientes como copia local.** Cada foto que se abre (desde el selector o compartida) se copia tal cual,
   sin recomprimir, a `files/recent/` dentro de la app (`FileRecentImagesRepository` en `:core:image`).
   Así funciona igual sin importar de dónde vino la foto, y el editor siempre la abre desde la copia.
   - El id es el SHA-256 del contenido: la misma foto abierta dos veces no se repite.
   - Se guardan hasta `ImageConfig.recentLimit` (12); al pasar el límite se borra la más vieja.
   - Cada una lleva una miniatura WebP de 256 px, generada al copiarla.
   - El orden vive en `index.tsv`, que se escribe en un temporal y se renombra para no dejarlo a medias.
     La lógica del orden (`RecentIndex`) no depende de Android y tiene pruebas en JVM.
2. **Compartir:** `MainActivity` acepta `SEND` y `SEND_MULTIPLE` con `image/*` y es `singleTask`,
   para que compartir con la app ya abierta no cree otra instancia con su propia copia de los modelos.
   La Activity deja los Uri en `SharedImageInbox` (singleton de `:core:image`) y el editor los recoge.
   Así el editor no depende de Intents y el envío no se pierde si el editor aún no existe.
   Con varias fotos, todas pasan a recientes y se abre la primera.
3. **Interfaz:** sin foto abierta, la cuadrícula de recientes aparece debajo de "Abrir imagen".
   Con una foto abierta, el ícono de historial abre la misma cuadrícula en una hoja inferior.
   Mantener presionada una miniatura la quita, y "Vaciar" las borra todas.
   Quitar una foto de recientes solo borra la copia: el original sigue en la galería.

## Alternativas descartadas

- **Guardar Uri con permiso permanente:** no sirve para lo compartido desde la galería, y el límite de
  permisos permanentes por app obliga a administrarlos igual.
- **Pedir `READ_MEDIA_IMAGES` y guardar el id de MediaStore:** suma un permiso sensible que la app
  hoy no necesita, solo para un atajo de pruebas.

## Consecuencias

- Ocupa espacio: unas 12 fotos de cámara son entre 50 y 100 MB en el almacenamiento privado de la app.
  El límite se ajusta en `ImageConfig`.
- Abrir una foto cuesta una copia más (decenas de ms), pero después se abre sin depender de otra app.
- Las copias se borran al desinstalar la app o al usar "Vaciar".
