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
    val driftAltLow: Color? = null,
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
     * Smooth ~45s cosine ping-pong drift between curated safe stops (never a 360° rainbow).
     * For zero-blue palettes, interpolating between curated RGB stops guarantees B = 0 at every frame.
     */
    fun drifted(driftPhase01: Float): SleepPalette {
        val altMid = driftAltMid ?: return this
        val altHigh = driftAltHigh ?: return this
        val altLow = driftAltLow ?: low
        val w = (0.5f - 0.5f * cos(driftPhase01 * 2f * PI.toFloat())).coerceIn(0f, 1f)
        return copy(
            low = lerp(low, altLow, w),
            mid = lerp(mid, altMid, w),
            high = lerp(high, altHigh, w),
            accent = lerp(accent, altHigh, w * 0.65f)
        )
    }

    fun swatchColor(saturation: Float = 0.65f, intensity: Float = 0.75f): Color =
        adjusted(mid, saturation, intensity)
}

object SleepPalettes {
    val all: List<SleepPalette> = listOf(
        // Strict zero-blue (B = 0x00) drifting from deep crimson -> warm ember-amber
        SleepPalette(
            id = "zero_blue",
            label = "Zero-Blue",
            low = Color(0xFF2B0600),
            mid = Color(0xFF7A1104),
            high = Color(0xFFB52B06),
            accent = Color(0xFFD65108),
            driftAltLow = Color(0xFF3E1800),
            driftAltMid = Color(0xFFBA5804),
            driftAltHigh = Color(0xFFE08C0A)
        ),
        // Cozy candlelight drifting from terracotta -> soft honey amber (B = 0)
        SleepPalette(
            id = "candlelight",
            label = "Candle",
            low = Color(0xFF331004),
            mid = Color(0xFF9E2C0A),
            high = Color(0xFFC96212),
            accent = Color(0xFFE08E1E),
            driftAltLow = Color(0xFF422200),
            driftAltMid = Color(0xFFC98010),
            driftAltHigh = Color(0xFFEAB230)
        ),
        // Soft ultra-low-blue dusk clay drifting rose-brown -> warm peach-amber
        SleepPalette(
            id = "dusk_clay",
            label = "Clay",
            low = Color(0xFF26090B),
            mid = Color(0xFF82242B),
            high = Color(0xFFB54E3E),
            accent = Color(0xFFD47B56),
            driftAltLow = Color(0xFF33160A),
            driftAltMid = Color(0xFFB36330),
            driftAltHigh = Color(0xFFDE9A58)
        ),
        // Ember drifting coral-terracotta -> warm golden peach
        SleepPalette(
            id = "ember",
            label = "Ember",
            low = Color(0xFF6B2820),
            mid = Color(0xFFC96448),
            high = Color(0xFFEBA888),
            accent = Color(0xFFF5C8B0),
            driftAltLow = Color(0xFF6E431E),
            driftAltMid = Color(0xFFD9984C),
            driftAltHigh = Color(0xFFF2CFA0)
        ),
        // Lavender drifting violet-indigo -> dusty rose-plum
        SleepPalette(
            id = "lavender",
            label = "Lavender",
            low = Color(0xFF342654),
            mid = Color(0xFF7B6BBF),
            high = Color(0xFFB8AEE3),
            accent = Color(0xFFD4CCF0),
            driftAltLow = Color(0xFF4D2448),
            driftAltMid = Color(0xFFB56E9E),
            driftAltHigh = Color(0xFFE0AECB)
        ),
        // Moss drifting deep sea-teal -> soft olive sage
        SleepPalette(
            id = "moss",
            label = "Moss",
            low = Color(0xFF1A3D3E),
            mid = Color(0xFF4A9494),
            high = Color(0xFF9AC9C9),
            accent = Color(0xFFBCE0E0),
            driftAltLow = Color(0xFF2C3F24),
            driftAltMid = Color(0xFF7FA665),
            driftAltHigh = Color(0xFFBDD4A4)
        ),
        // Rose drifting muted berry -> warm apricot rose
        SleepPalette(
            id = "rose",
            label = "Rose",
            low = Color(0xFF4F2138),
            mid = Color(0xFFAD587C),
            high = Color(0xFFDE9EB8),
            accent = Color(0xFFEDC2D4),
            driftAltLow = Color(0xFF5C2F20),
            driftAltMid = Color(0xFFC97852),
            driftAltHigh = Color(0xFFEBB496)
        )
    )

    fun byId(id: String): SleepPalette = all.firstOrNull { it.id == id } ?: all.first()
}
