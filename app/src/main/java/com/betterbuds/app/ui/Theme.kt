package com.betterbuds.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Left is blue and right is orange, like the markings inside the Buds3 Pro case. */
data class Sides(val left: Color, val right: Color, val case: Color)

val LocalSides = staticCompositionLocalOf { Sides(Color.Blue, Color.Red, Color.Gray) }

private val Dark = darkColorScheme(
    primary = Color(0xFFF1F4F6), onPrimary = Color(0xFF14181C),
    secondaryContainer = Color(0xFF333C43), onSecondaryContainer = Color(0xFFF1F4F6),
    background = Color(0xFF0B0D0F), onBackground = Color(0xFFF1F4F6),
    surface = Color(0xFF0B0D0F), onSurface = Color(0xFFF1F4F6),
    surfaceContainer = Color(0xFF171B1F), surfaceContainerHigh = Color(0xFF262D33), surfaceContainerHighest = Color(0xFF333C43),
    onSurfaceVariant = Color(0xFFA3AEB6), outline = Color(0xFF6B767E), outlineVariant = Color(0xFF2A3137),
)
private val Light = lightColorScheme(
    primary = Color(0xFF14181C), onPrimary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD5DBDF), onSecondaryContainer = Color(0xFF14181C),
    background = Color(0xFFEDF0F2), onBackground = Color(0xFF14181C),
    surface = Color(0xFFEDF0F2), onSurface = Color(0xFF14181C),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFE3E8EB), surfaceContainerHighest = Color(0xFFD5DBDF),
    onSurfaceVariant = Color(0xFF5A646C), outline = Color(0xFF87929A), outlineVariant = Color(0xFFDDE2E5),
)

@Composable
fun BetterBudsTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val sides = if (dark) Sides(Color(0xFF6FB1FF), Color(0xFFFF9A4D), Color(0xFFC6CED4))
    else Sides(Color(0xFF1F6FD6), Color(0xFFC4560B), Color(0xFF5A646C))
    androidx.compose.runtime.CompositionLocalProvider(LocalSides provides sides) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
