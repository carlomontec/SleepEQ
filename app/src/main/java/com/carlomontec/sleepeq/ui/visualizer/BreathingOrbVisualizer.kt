package com.carlomontec.sleepeq.ui.visualizer

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.carlomontec.sleepeq.audio.AudioFrame
import com.carlomontec.sleepeq.data.VisualizerSettings
import com.carlomontec.sleepeq.ui.theme.SleepPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Calming OLED Breathing Orb:
 * - Follows a 0.1 Hz (10s) resonance breath cycle (~4.2s expand / ~5.8s contract).
 * - Gently reacts to smoothed bass & low-mid energy without harsh flashes.
 * - Keeps 65-85% of the screen pure #000000.
 */
class BreathingOrbVisualizer : VisualizerRenderer {
    override val id: String = "breathing_orb"
    override val label: String = "Orb"

    @Composable
    override fun Render(
        frame: AudioFrame,
        palette: SleepPalette,
        settings: VisualizerSettings,
        modifier: Modifier
    ) {
        val transition = rememberInfiniteTransition(label = "breathOrb")
        val breathProgress by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "breathCycle"
        )

        // Asymmetric physiological breath curve: ~4.2s inhale, ~5.8s slower exhale
        val breath = if (breathProgress < 0.42f) {
            val t = breathProgress / 0.42f
            0.5f - 0.5f * cos(t * PI.toFloat())
        } else {
            val t = (breathProgress - 0.42f) / 0.58f
            0.5f + 0.5f * cos(t * PI.toFloat())
        }

        // Gentle, damped audio modulation from bass + low-mid energy
        val musicEnergy = (frame.bass * 0.7f + frame.mid * 0.3f).coerceIn(0f, 1f)
        val audioBoost = 0.08f * musicEnergy

        val coreColor = palette.adjusted(palette.high, settings.saturation, settings.intensity)
        val midColor = palette.adjusted(palette.mid, settings.saturation, settings.intensity)
        val outerColor = palette.adjusted(palette.low, settings.saturation, settings.intensity)

        Canvas(modifier = modifier.fillMaxSize()) {
            val minDim = min(size.width, size.height)
            val center = Offset(size.width / 2f, size.height * 0.54f)

            // Outer ambient halo
            val baseRadius = minDim * (0.28f + breath * 0.09f + audioBoost * 1.15f)
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to midColor.copy(alpha = (0.34f + musicEnergy * 0.14f).coerceIn(0f, 0.55f)),
                        0.45f to outerColor.copy(alpha = (0.20f + breath * 0.08f).coerceIn(0f, 0.35f)),
                        1.0f to Color.Transparent
                    ),
                    center = center,
                    radius = baseRadius * 1.45f
                ),
                radius = baseRadius * 1.45f,
                center = center
            )

            // Inner soft breathing core with subtle organic drift
            val wobbleX = sin(breathProgress * 2f * PI.toFloat()) * minDim * 0.008f
            val wobbleY = cos(breathProgress * 2f * PI.toFloat()) * minDim * 0.008f
            val innerCenter = Offset(center.x + wobbleX, center.y + wobbleY)
            val innerRadius = minDim * (0.14f + breath * 0.055f + audioBoost * 0.9f)

            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0.0f to coreColor.copy(alpha = (0.48f + musicEnergy * 0.18f).coerceIn(0f, 0.72f)),
                        0.55f to midColor.copy(alpha = (0.24f + musicEnergy * 0.10f).coerceIn(0f, 0.42f)),
                        1.0f to Color.Transparent
                    ),
                    center = innerCenter,
                    radius = innerRadius
                ),
                radius = innerRadius,
                center = innerCenter
            )
        }
    }
}
