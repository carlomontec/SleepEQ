package com.carlomontec.sleepeq.ui.theme

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.cos

data class SleepPalette(
    val id: String,
    val label: String,
    val low: Color,
    val mid: Color,
    val high: Color,
    val accent: Color,
    val driftAltMid: Color? = null,
    val driftAltHigh: Color? = null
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

    /**
     * Smooth ~60s cosine ping-pong drift between curated safe stops (never a 360° rainbow).
     * For zero-blue palettes, interpolating between curated RGB stops guarantees B = 0 at every frame.
     */
    fun drifted(driftPhase01: Float): SleepPalette {
        val altMid = driftAltMid ?: return this
        val altHigh = driftAltHigh ?: return this
        val w = (0.5f - 0.5f * cos(driftPhase01 * 2f * PI.toFloat())).coerceIn(0f, 1f)
        return copy(
            mid = lerp(mid, altMid, w),
            high = lerp(high, altHigh, w),
            accent = lerp(accent, altHigh, w * 0.5f)
        )
    }

    fun swatchColor(saturation: Float = 0.65f, intensity: Float = 0.75f): Color =
        adjusted(mid, saturation, intensity)
}

object SleepPalettes {
    val all: List<SleepPalette> = listOf(
        // Strict zero-blue (B = 0x00) for maximum melatonin safety on OLED
        SleepPalette(
            id = "zero_blue",
            label = "Zero-Blue",
            low = Color(0xFF2B0600),
            mid = Color(0xFF6E1208),
            high = Color(0xFF9E2B0E),
            accent = Color(0xFFBA4A14),
            driftAltMid = Color(0xFF9E2B0E),
            driftAltHigh = Color(0xFFBA4A14)
        ),
        // Cozy ~1800-2000K candlelight / terracotta (B ≈ 0)
        SleepPalette(
            id = "candlelight",
            label = "Candle",
            low = Color(0xFF331004),
            mid = Color(0xFF8C3212),
            high = Color(0xFFB55B18),
            accent = Color(0xFFC97A22),
            driftAltMid = Color(0xFFB55B18),
            driftAltHigh = Color(0xFFC97A22)
        ),
        // Soft ultra-low-blue dusk clay
        SleepPalette(
            id = "dusk_clay",
            label = "Clay",
            low = Color(0xFF26090B),
            mid = Color(0xFF6E2422),
            high = Color(0xFF963B28),
            accent = Color(0xFFB35E34),
            driftAltMid = Color(0xFF963B28),
            driftAltHigh = Color(0xFFB35E34)
        ),
        // Original muted palettes (with subtle constrained warm/cool drift pairs)
        SleepPalette(
            id = "ember",
            label = "Ember",
            low = Color(0xFF6B3424),
            mid = Color(0xFFC47A5A),
            high = Color(0xFFE9C3A3),
            accent = Color(0xFFF2D5BE),
            driftAltMid = Color(0xFFB86044),
            driftAltHigh = Color(0xFFDA9F78)
        ),
        SleepPalette(
            id = "lavender",
            label = "Lavender",
            low = Color(0xFF3A2D54),
            mid = Color(0xFF8C7AB8),
            high = Color(0xFFC9BFE3),
            accent = Color(0xFFDAD3ED),
            driftAltMid = Color(0xFF7B6AA4),
            driftAltHigh = Color(0xFFB39AC9)
        ),
        SleepPalette(
            id = "moss",
            label = "Moss",
            low = Color(0xFF213F3A),
            mid = Color(0xFF5D9B8E),
            high = Color(0xFFA9D1C5),
            accent = Color(0xFFC2E2D8),
            driftAltMid = Color(0xFF4D867B),
            driftAltHigh = Color(0xFF8BB7AC)
        ),
        SleepPalette(
            id = "rose",
            label = "Rose",
            low = Color(0xFF4F2838),
            mid = Color(0xFFA8647D),
            high = Color(0xFFDBAEBD),
            accent = Color(0xFFEAC8D3),
            driftAltMid = Color(0xFF8F4C5D),
            driftAltHigh = Color(0xFFC6939F)
        )
    )

    fun byId(id: String): SleepPalette = all.firstOrNull { it.id == id } ?: all.first()
}
