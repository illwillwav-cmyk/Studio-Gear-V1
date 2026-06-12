package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val CleanMinimalistColorScheme = lightColorScheme(
    primary = MinimalistPrimary,
    secondary = MinimalistSecondary,
    tertiary = MinimalistTertiary,
    background = MinimalistBg,
    surface = MinimalistSurface,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    surfaceVariant = MinimalistAltBg,
    onSurfaceVariant = TextSecondary,
    outline = MinimalistOutline,
    error = Color(0xFFBA1A1A)
)

private val DarkMinimalistColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    secondary = Color(0xFF8E8E93),
    tertiary = Color(0xFF48484A),
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFFAEB0B2),
    outline = Color(0xFF3A3A3C),
    error = Color(0xFFFF453A)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false, 
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkMinimalistColorScheme else CleanMinimalistColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
