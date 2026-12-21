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
 * Three-band OLED Breathing Orbs with slow, organic full-screen wandering:
 * - Bass orb (low color)
 * - Mid orb (mid color)
 * - Highs orb (high/accent color)
 * Uses incommensurate Lissajous sine frequencies so the orbs drift lazily across
 * the whole screen without repeating stiff loops.
 */
class BreathingOrbVisualizer : VisualizerRenderer {
    override val id: String = "breathing_orb"
    override val label: String = "Orbs"

    @Composable
    override fun Render(
        frame: AudioFrame,
        palette: SleepPalette,
        settings: VisualizerSettings,
        modifier: Modifier
    ) {
        val transition = rememberInfiniteTransition(label = "breathOrbs")
        val breathCycle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 10_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "breathCycle"
        )
        val wanderTime by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 240_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wanderTime"
        )

        val bassColor = palette.adjusted(palette.low, settings.saturation, settings.intensity)
        val midColor = palette.adjusted(palette.mid, settings.saturation, settings.intensity)
        val highColor = palette.adjusted(palette.high, settings.saturation, settings.intensity)
        val accentColor = palette.adjusted(palette.accent, settings.saturation, settings.intensity)

        Canvas(modifier = modifier.fillMaxSize()) {
            val minDim = min(size.width, size.height)

            val specs = listOf(
                Triple(frame.bass, bassColor, midColor),
                Triple(frame.mid, midColor, highColor),
                Triple(frame.treble, highColor, accentColor)
            )
            val breathOffsets = listOf(0f, 0.33f, 0.66f)
            // Slow incommensurate X/Y frequencies per orb (integer ratios close nicely at 120s)
            val wanderParams = listOf(
                floatArrayOf(2f, 3f, 0.4f, 1.1f),   // Bass
                floatArrayOf(3f, 2f, 2.2f, 0.5f),   // Mid
                floatArrayOf(4f, 3f, 4.1f, 2.7f)    // Highs
            )

            specs.forEachIndexed { idx, (rawEnergy, outer, inner) ->
                val energy = rawEnergy.coerceIn(0f, 1f)
                val p = (breathCycle + breathOffsets[idx]) % 1f
                val breath = if (p < 0.42f) {
                    val t = p / 0.42f
                    0.5f - 0.5f * cos(t * PI.toFloat())
                } else {
                    val t = (p - 0.42f) / 0.58f
                    0.5f + 0.5f * cos(t * PI.toFloat())
                }

                val wp = wanderParams[idx]
                val xFrac = 0.5f + 0.34f * sin(wanderTime * wp[0] + wp[2])
                val yFrac = 0.52f + 0.28f * cos(wanderTime * wp[1] + wp[3])
                val orbCenter = Offset(size.width * xFrac, size.height * yFrac)

                val sizeBase = if (idx == 1) 0.23f else 0.20f
                val musicBoost = 0.24f * energy
                val outerRadius = minDim * (sizeBase + breath * 0.07f + musicBoost * 0.85f)
                val innerRadius = minDim * (sizeBase * 0.58f + breath * 0.045f + musicBoost * 0.65f)

                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to outer.copy(alpha = (0.38f + energy * 0.28f).coerceIn(0f, 0.72f)),
                            0.5f to outer.copy(alpha = (0.16f + energy * 0.16f).coerceIn(0f, 0.38f)),
                            1.0f to Color.Transparent
                        ),
                        center = orbCenter,
                        radius = outerRadius
                    ),
                    radius = outerRadius,
                    center = orbCenter
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.0f to inner.copy(alpha = (0.48f + energy * 0.42f).coerceIn(0f, 0.90f)),
                            0.55f to outer.copy(alpha = (0.24f + energy * 0.22f).coerceIn(0f, 0.52f)),
                            1.0f to Color.Transparent
                        ),
                        center = orbCenter,
                        radius = innerRadius
                    ),
                    radius = innerRadius,
                    center = orbCenter
                )
            }
        }
    }
}
