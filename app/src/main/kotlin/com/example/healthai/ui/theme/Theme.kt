package com.example.healthai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Blue600 = Color(0xFF2563EB)
val Blue700 = Color(0xFF1D4ED8)
val Blue50 = Color(0xFFEFF6FF)

val Slate900 = Color(0xFF0F172A)
val Slate800 = Color(0xFF1E293B)
val Slate500 = Color(0xFF64748B)
val Slate400 = Color(0xFF94A3B8)
val Slate200 = Color(0xFFE2E8F0)
val Slate50 = Color(0xFFF8FAFC)

val Rose600 = Color(0xFFDC2626)
val Rose100 = Color(0xFFFEE2E2)
val Rose50 = Color(0xFFFEF2F2)

val Emerald600 = Color(0xFF059669)
val Emerald100 = Color(0xFFD1FAE5)
val Emerald50 = Color(0xFFECFDF5)

val Amber900 = Color(0xFF78350F)
val Amber150 = Color(0xFFFEF3C7)

private val LightColorScheme = lightColorScheme(
    primary = Blue600,
    secondary = Blue700,
    background = Slate50,
    surface = Color.White,
    onPrimary = Color.White,
    onSecondary = Color.White,
    onBackground = Slate900,
    onSurface = Slate800,
    error = Rose600
)

@Composable
fun HealthAITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Keep it as a beautiful unified soft light theme to prevent eye-strain for elder patients
    MaterialTheme(
        colorScheme = LightColorScheme,
        content = content
    )
}
