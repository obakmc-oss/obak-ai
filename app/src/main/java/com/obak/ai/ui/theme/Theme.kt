package com.obak.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val SunsetPurple = Color(0xFF7C3AED)
val SunsetPink = Color(0xFFEC4899)
val SunsetBg = Color(0xFFF0EEFF)
val SunsetCard = Color(0xFFDCD3FF)
val SunsetText = Color(0xFF2A1450)
val SunsetMuted = Color(0xFF7A6A9A)

private val SunsetScheme = lightColorScheme(
    primary = SunsetPurple,
    secondary = SunsetPink,
    background = SunsetBg,
    surface = Color.White,
    onBackground = SunsetText,
    onSurface = SunsetText,
    surfaceVariant = SunsetCard
)

@Composable
fun ObakTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SunsetScheme,
        typography = Typography(),
        content = content
    )
}