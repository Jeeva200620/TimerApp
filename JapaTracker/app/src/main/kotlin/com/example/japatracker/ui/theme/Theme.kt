package com.example.japatracker.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val JapaDarkColorScheme = darkColorScheme(
    primary = Color(0xFFF59E0B),
    onPrimary = Color(0xFF1F1300),
    primaryContainer = Color(0xFF4A2E00),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = Color(0xFFD97706),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFF14110E),
    onBackground = Color(0xFFF7F2EC),
    surface = Color(0xFF1E1A16),
    onSurface = Color(0xFFF7F2EC),
    surfaceVariant = Color(0xFF2B251F),
    onSurfaceVariant = Color(0xFFCFC6BC),
    outline = Color(0xFF473E35)
)

@Composable
fun JapaTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = JapaDarkColorScheme,
        content = content
    )
}
