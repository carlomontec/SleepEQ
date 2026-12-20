package com.carlomontec.sleepeq.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val OledBlack = Color(0xFF000000)

private val SleepColorScheme = darkColorScheme(
    background = OledBlack,
    surface = OledBlack,
    onBackground = Color(0xFFD8D8D8),
    onSurface = Color(0xFFD8D8D8)
)

@Composable
fun SleepEqTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SleepColorScheme,
        typography = SleepEqTypography,
        content = content
    )
}
