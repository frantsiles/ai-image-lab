package com.frantsiles.aiimagelab.core.designsystem

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Paleta propia para cuando no se usa el color dinámico del sistema
private val Accent = Color(0xFF7C5CFF)
private val AccentDark = Color(0xFFB9A8FF)

private val LightColors = lightColorScheme(primary = Accent, secondary = Color(0xFF00A3A3))
private val DarkColors = darkColorScheme(primary = AccentDark, secondary = Color(0xFF5FD4D4))

/**
 * Tema de la app. Por defecto usa Material You (Android 12+, siempre disponible con minSdk 33).
 */
@Composable
fun AIImageLabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && darkTheme -> dynamicDarkColorScheme(LocalContext.current)
        dynamicColor -> dynamicLightColorScheme(LocalContext.current)
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
