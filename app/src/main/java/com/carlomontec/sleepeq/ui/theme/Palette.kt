package com.carlomontec.sleepeq.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb

data class SleepPalette(
    val id: String,
    val label: String,
    val low: Color,
    val mid: Color,
    val high: Color,
    val accent: Color
) {
    /**
     * Adjusts saturation (0 = monochrome neutral, 1 = full palette chroma)
     * and intensity (scales luminance smoothly for dark-room OLED comfort).
     */
    fun adjusted(color: Color, saturation: Float, intensity: Float): Color {
        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(color.toArgb(), hsv)
        hsv[1] = (hsv[1] * saturation.coerceIn(0f, 1.4f)).coerceIn(0f, 1f)
        val brightnessScale = 0.22f + intensity.coerceIn(0f, 1f) * 0.78f
        hsv[2] = (hsv[2] * brightnessScale).coerceIn(0f, 1f)
        return Color(AndroidColor.HSVToColor(hsv))
    }

    fun swatchColor(saturation: Float = 0.65f, intensity: Float = 0.75f): Color =
        adjusted(mid, saturation, intensity)
}

object SleepPalettes {
    val all: List<SleepPalette> = listOf(
        SleepPalette(
            id = "ember",
            label = "Ember",
            low = Color(0xFF6B3424),
            mid = Color(0xFFC47A5A),
            high = Color(0xFFE9C3A3),
            accent = Color(0xFFF2D5BE)
        ),
        SleepPalette(
            id = "lavender",
            label = "Lavender",
            low = Color(0xFF3A2D54),
            mid = Color(0xFF8C7AB8),
            high = Color(0xFFC9BFE3),
            accent = Color(0xFFDAD3ED)
        ),
        SleepPalette(
            id = "moss",
            label = "Moss",
            low = Color(0xFF213F3A),
            mid = Color(0xFF5D9B8E),
            high = Color(0xFFA9D1C5),
            accent = Color(0xFFC2E2D8)
        ),
        SleepPalette(
            id = "rose",
            label = "Rose",
            low = Color(0xFF4F2838),
            mid = Color(0xFFA8647D),
            high = Color(0xFFDBAEBD),
            accent = Color(0xFFEAC8D3)
        )
    )

    fun byId(id: String): SleepPalette = all.firstOrNull { it.id == id } ?: all.first()
}
