package com.frantsiles.aiimagelab.feature.editor

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameAspectTest {

    @Test
    fun `mejorar resolucion x4 conserva la forma`() {
        assertTrue(EditorUiState.sameAspect(1000, 750, 4000, 3000))
    }

    @Test
    fun `acepta el redondeo de un pixel al escalar`() {
        assertTrue(EditorUiState.sameAspect(1001, 750, 4000, 3000))
    }

    @Test
    fun `rotar o recortar cambia la forma`() {
        assertFalse(EditorUiState.sameAspect(4000, 3000, 3000, 4000))
        assertFalse(EditorUiState.sameAspect(4000, 3000, 3000, 3000))
    }

    @Test
    fun `tamanos invalidos no se comparan`() {
        assertFalse(EditorUiState.sameAspect(0, 10, 10, 10))
    }
}
