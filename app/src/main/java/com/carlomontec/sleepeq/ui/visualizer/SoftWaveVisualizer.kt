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
 * Calming Organic Wave visualizer with fading ambient mist:
 * Three thick, feathered sine contours floating over soft vertical smoke/mist gradients
 * that dissolve cleanly into pure #000000 OLED.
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
            val mistBottomY = size.height * 0.94f
            val steps = 72

            val layers = listOf(
                Triple(frame.bass, lowColor.copy(alpha = 0.65f), 1.4f to 0f),
                Triple(frame.mid, midColor.copy(alpha = 0.70f), 2.1f to 1.8f),
                Triple(frame.treble, highColor.copy(alpha = 0.60f), 2.8f to 3.4f)
            )

            layers.forEachIndexed { idx, (energy, color, freqAndOffset) ->
                val (freq, phaseOffset) = freqAndOffset
                val amplitude = size.height * (0.045f + energy * 0.14f)
                val linePath = Path()
                val mistPath = Path()

                for (i in 0..steps) {
                    val u = i.toFloat() / steps
                    val x = u * size.width
                    val envelope = sin(u * PI).toFloat()
                    val y = centerY + sin(u * freq * PI.toFloat() * 2f + phase + phaseOffset) *
                        amplitude * envelope
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        mistPath.moveTo(x, y)
                    } else {
                        linePath.lineTo(x, y)
                        mistPath.lineTo(x, y)
                    }
                }

                // Close mist polygon down to fading OLED floor
                mistPath.lineTo(size.width, mistBottomY)
                mistPath.lineTo(0f, mistBottomY)
                mistPath.close()

                // Soft smoke/mist fill under each wave
                val mistAlpha = (0.14f + energy * 0.12f).coerceIn(0f, 0.30f)
                drawPath(
                    path = mistPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            color.copy(alpha = mistAlpha),
                            color.copy(alpha = mistAlpha * 0.42f),
                            Color.Transparent
                        ),
                        startY = centerY - amplitude,
                        endY = mistBottomY
                    )
                )

                // Broad outer smoke halo stroke
                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, color.copy(alpha = color.alpha * 0.28f), Color.Transparent)
                    ),
                    style = Stroke(width = (56f - idx * 8f).coerceAtLeast(32f), cap = StrokeCap.Round)
                )

                // Thick primary wave contour
                drawPath(
                    path = linePath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, color, Color.Transparent)
                    ),
                    style = Stroke(width = (11f - idx * 1.5f).coerceAtLeast(7f), cap = StrokeCap.Round)
                )
            }
        }
    }
}
