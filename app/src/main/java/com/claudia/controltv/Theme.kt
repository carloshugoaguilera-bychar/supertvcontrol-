package com.claudia.controltv

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Colores tomados del icono: azul oscuro, celeste de las ondas y rojo solo para apagar. */
private val Dark = darkColorScheme(
    primary = Color(0xFF6EB6FF),
    onPrimary = Color(0xFF052046),
    primaryContainer = Color(0xFF17407A),
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondaryContainer = Color(0xFF1B3054),
    onSecondaryContainer = Color(0xFFE8F0FC),
    background = Color(0xFF081326),
    onBackground = Color(0xFFEEF3FC),
    surface = Color(0xFF081326),
    onSurface = Color(0xFFEEF3FC),
    surfaceVariant = Color(0xFF101F3C),
    onSurfaceVariant = Color(0xFFA9B8D4),
    surfaceContainerLow = Color(0xFF0C1930),
    surfaceContainer = Color(0xFF0F1D37),
    surfaceContainerHigh = Color(0xFF12223F),
    surfaceContainerHighest = Color(0xFF152747),
    outline = Color(0xFF5B6F96),
    outlineVariant = Color(0xFF24375C)
)

private val Light = lightColorScheme(
    primary = Color(0xFF0D4FB3),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6E6FF),
    onPrimaryContainer = Color(0xFF0D2B5E),
    secondaryContainer = Color(0xFFDFE7F5),
    onSecondaryContainer = Color(0xFF0D2B5E),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF101828),
    surface = Color(0xFFF6F8FC),
    onSurface = Color(0xFF101828),
    surfaceVariant = Color(0xFFEAEFF8),
    onSurfaceVariant = Color(0xFF47536F),
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    surfaceContainerHighest = Color.White,
    outline = Color(0xFF7786A6),
    outlineVariant = Color(0xFFD3DBEA)
)

@Composable
fun ControlTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
