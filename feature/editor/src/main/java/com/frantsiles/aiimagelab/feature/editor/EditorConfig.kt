package com.frantsiles.aiimagelab.feature.editor

/**
 * @property maxUndoSteps pasos de deshacer. Cada paso guarda un Bitmap completo
 *   (~48 MB a 4096x3072), así que el número tiene un costo directo en memoria nativa.
 * @property exportNamePrefix prefijo del nombre del archivo exportado.
 */
data class EditorConfig(
    val maxUndoSteps: Int = 5,
    val exportNamePrefix: String = "AIImageLab_",
)
