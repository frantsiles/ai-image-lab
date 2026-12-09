package com.frantsiles.aiimagelab.feature.editor

import com.frantsiles.aiimagelab.core.ai.InferenceBackend

/**
 * @property maxUndoSteps pasos de deshacer. Cada paso guarda un Bitmap completo
 *   (~48 MB a 4096x3072), así que el número tiene un costo directo en memoria nativa.
 * @property exportNamePrefix prefijo del nombre del archivo exportado.
 * @property backendPreference orden en que el editor prueba los backends de una herramienta de IA;
 *   si uno no está disponible en el equipo, pasa al siguiente.
 * @property eraseModelPreference orden de los modelos de borrar objetos en el selector; el primero
 *   es el predeterminado. LaMa va primero: en GPU tarda menos de 1 s y rellena mucho mejor los
 *   huecos grandes (ver ADR 0005). Los modelos que no aparecen van al final.
 */
data class EditorConfig(
    val maxUndoSteps: Int = 5,
    val exportNamePrefix: String = "AIImageLab_",
    val backendPreference: List<InferenceBackend> = listOf(
        InferenceBackend.NPU,
        InferenceBackend.GPU,
        InferenceBackend.CPU,
    ),
    val eraseModelPreference: List<String> = listOf("LaMa", "MI-GAN"),
)
