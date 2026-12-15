package com.syedmsidsm.prayerreminder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Indigo = Color(0xFF23306B)
val Night = Color(0xFF121833)
val Dawn = Color(0xFFF2A65A)      // accent, only on dark
val DawnText = Color(0xFFA65A14)  // accent text on light
val Mist = Color(0xFFF4F5F9)
val Ink = Color(0xFF161B33)
val Slate = Color(0xFF5B6280)

private val Light = lightColorScheme(
    primary = Indigo, onPrimary = Mist, secondary = DawnText, onSecondary = Mist,
    background = Mist, onBackground = Ink, surface = Mist, onSurface = Ink, onSurfaceVariant = Slate,
    surfaceContainer = Color.White, surfaceContainerHighest = Color.White, surfaceContainerHigh = Color.White, secondaryContainer = Color(0xFFE7E9F3), onSecondaryContainer = Indigo
)

private val Dark = darkColorScheme(
    primary = Dawn, onPrimary = Night, secondary = Dawn, onSecondary = Night,
    background = Night, onBackground = Mist, surface = Night, onSurface = Mist,
    surfaceContainer = Night, surfaceContainerHighest = Color(0xFF1E2650), surfaceContainerHigh = Color(0xFF1E2650), secondaryContainer = Color(0xFF1E2650), onSecondaryContainer = Mist
)

@Composable
fun SaffTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
