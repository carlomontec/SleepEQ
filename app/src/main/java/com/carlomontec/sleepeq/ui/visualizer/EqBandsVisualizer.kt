package com.carlomontec.sleepeq.ui.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.carlomontec.sleepeq.audio.AudioFrame
import com.carlomontec.sleepeq.data.VisualizerSettings
import com.carlomontec.sleepeq.ui.theme.SleepPalette

/**
 * v1 visualizer style:
 * Soft rounded EQ bands with muted vertical gradient, subtle floating peak caps,
 * and an optional faint floor reflection tailored for pure #000000 OLED screens.
 */
class EqBandsVisualizer : VisualizerRenderer {
    override val id: String = "eq_bands"
    override val label: String = "EQ Bands"

    @Composable
    override fun Render(
        frame: AudioFrame,
        palette: SleepPalette,
        settings: VisualizerSettings,
        modifier: Modifier
    ) {
        val lowColor = palette.adjusted(palette.low, settings.saturation, settings.intensity)
        val midColor = palette.adjusted(palette.mid, settings.saturation, settings.intensity)
        val highColor = palette.adjusted(palette.high, settings.saturation, settings.intensity)
        val peakColor = palette.adjusted(palette.accent, settings.saturation * 0.85f, settings.intensity)
        val showReflection = settings.showMirrorReflection

        Canvas(modifier = modifier.fillMaxSize()) {
            val count = frame.bands.size
            if (count == 0) return@Canvas

            val horizontalPad = size.width * 0.08f
            val usableWidth = (size.width - horizontalPad * 2f).coerceAtLeast(1f)
            val gap = usableWidth * 0.012f
            val barWidth = ((usableWidth - gap * (count - 1)) / count).coerceAtLeast(2f)
            val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

            val baselineY = if (showReflection) size.height * 0.66f else size.height * 0.78f
            val maxBarHeight = if (showReflection) size.height * 0.44f else size.height * 0.56f
            val minRestingHeight = barWidth * 0.55f

            val barBrush = Brush.verticalGradient(
                colors = listOf(highColor, midColor, lowColor),
                startY = baselineY - maxBarHeight,
                endY = baselineY
            )

            // Faint horizon hairline
            drawLine(
                color = lowColor.copy(alpha = 0.25f),
                start = Offset(horizontalPad, baselineY + 1f),
                end = Offset(size.width - horizontalPad, baselineY + 1f),
                strokeWidth = 1.5f
            )

            for (i in 0 until count) {
                val energy = frame.bands[i].coerceIn(0f, 1f)
                val peak = frame.peaks.getOrElse(i) { energy }.coerceIn(0f, 1f)

                val x = horizontalPad + i * (barWidth + gap)
                val barHeight = (minRestingHeight + energy * (maxBarHeight - minRestingHeight))
                    .coerceAtMost(maxBarHeight)
                val topY = baselineY - barHeight

                // Main rounded EQ bar
                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset(x, topY),
                    size = Size(barWidth, barHeight),
                    cornerRadius = corner
                )

                // Soft floating peak pill
                if (peak > 0.05f) {
                    val peakY = baselineY - (minRestingHeight + peak * (maxBarHeight - minRestingHeight)) - barWidth * 0.65f
                    drawRoundRect(
                        color = peakColor.copy(alpha = (0.35f + peak * 0.45f).coerceIn(0f, 0.85f)),
                        topLeft = Offset(x, peakY),
                        size = Size(barWidth, (barWidth * 0.36f).coerceAtLeast(3f)),
                        cornerRadius = corner
                    )
                }

                // Subtle OLED reflection below baseline
                if (showReflection && barHeight > minRestingHeight) {
                    val reflectHeight = barHeight * 0.34f
                    val reflectBrush = Brush.verticalGradient(
                        colors = listOf(
                            lowColor.copy(alpha = 0.22f),
                            Color.Transparent
                        ),
                        startY = baselineY + 6f,
                        endY = baselineY + 6f + reflectHeight
                    )
                    drawRoundRect(
                        brush = reflectBrush,
                        topLeft = Offset(x, baselineY + 6f),
                        size = Size(barWidth, reflectHeight),
                        cornerRadius = corner
                    )
                }
            }
        }
    }
}
