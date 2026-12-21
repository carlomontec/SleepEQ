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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.carlomontec.sleepeq.audio.AudioFrame
import com.carlomontec.sleepeq.data.VisualizerSettings
import com.carlomontec.sleepeq.ui.theme.SleepPalette
import kotlin.math.PI
import kotlin.math.sin

/**
 * Calming low-spatial-frequency Organic Wave visualizer:
 * Three soft overlapping sine contours drifting slowly on pure #000000 OLED,
 * gently lifted by smoothed bass, mid, and treble energy.
 */
class SoftWaveVisualizer : VisualizerRenderer {
    override val id: String = "soft_wave"
    override val label: String = "Wave"

    @Composable
    override fun Render(
        frame: AudioFrame,
        palette: SleepPalette,
        settings: VisualizerSettings,
        modifier: Modifier
    ) {
        val transition = rememberInfiniteTransition(label = "softWave")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "wavePhase"
        )

        val lowColor = palette.adjusted(palette.low, settings.saturation, settings.intensity)
        val midColor = palette.adjusted(palette.mid, settings.saturation, settings.intensity)
        val highColor = palette.adjusted(palette.high, settings.saturation, settings.intensity)

        Canvas(modifier = modifier.fillMaxSize()) {
            val centerY = size.height * 0.56f
            val steps = 64

            val layers = listOf(
                Triple(frame.bass, lowColor.copy(alpha = 0.45f), 1.4f to 0f),
                Triple(frame.mid, midColor.copy(alpha = 0.50f), 2.1f to 1.8f),
                Triple(frame.treble, highColor.copy(alpha = 0.42f), 2.8f to 3.4f)
            )

            layers.forEachIndexed { idx, (energy, color, freqAndOffset) ->
                val (freq, phaseOffset) = freqAndOffset
                val amplitude = size.height * (0.03f + energy * 0.085f)
                val path = Path()
                for (i in 0..steps) {
                    val u = i.toFloat() / steps
                    val x = u * size.width
                    // Smooth taper to zero at screen edges so waves float in pure OLED black
                    val envelope = sin(u * PI).toFloat()
                    val y = centerY + sin(u * freq * PI.toFloat() * 2f + phase + phaseOffset) *
                        amplitude * envelope
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }

                // Soft feathered glow ribbon + crisp thin contour
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, color.copy(alpha = color.alpha * 0.35f), Color.Transparent)
                    ),
                    style = Stroke(width = (18f - idx * 3f).coerceAtLeast(8f), cap = StrokeCap.Round)
                )
                drawPath(
                    path = path,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, color, Color.Transparent)
                    ),
                    style = Stroke(width = 3.5f, cap = StrokeCap.Round)
                )
            }
        }
    }
}
