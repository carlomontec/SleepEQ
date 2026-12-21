package com.carlomontec.sleepeq.ui.visualizer

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.carlomontec.sleepeq.audio.AudioFrame
import com.carlomontec.sleepeq.data.VisualizerSettings
import com.carlomontec.sleepeq.ui.theme.SleepPalette
import kotlin.math.roundToInt

/**
 * Silky 60fps scrolling OLED Spectrogram:
 * - Same ultra-slow scroll speed (1 new averaged column every 8 audio frames ~185ms).
 * - Continuous sub-pixel horizontal translation driven by [withFrameNanos] so motion is
 *   fluid at 30–60+ fps instead of stepping once per column.
 */
class SpectrogramVisualizer : VisualizerRenderer {
    override val id: String = "spectrogram"
    override val label: String = "Gram"

    @Composable
    override fun Render(
        frame: AudioFrame,
        palette: SleepPalette,
        settings: VisualizerSettings,
        modifier: Modifier
    ) {
        val cols = 144
        val rows = AudioFrame.DEFAULT_BAND_COUNT
        val framesPerColumn = 8
        val expectedColumnIntervalNs = 186_000_000L // ~8 * (1024 / 44100s)

        val bitmap = remember {
            Bitmap.createBitmap(cols, rows, Bitmap.Config.ARGB_8888).apply {
                eraseColor(android.graphics.Color.BLACK)
            }
        }
        val rowPixels = remember { IntArray(cols) }
        val accum = remember { FloatArray(rows) }
        val accumCount = remember { mutableIntStateOf(0) }
        val tick = remember { mutableIntStateOf(0) }
        var lastShiftNs by remember { mutableLongStateOf(0L) }
        var subColOffset by remember { mutableFloatStateOf(0f) }

        val lowColor = palette.adjusted(palette.low, settings.saturation, settings.intensity)
        val midColor = palette.adjusted(palette.mid, settings.saturation, settings.intensity)
        val highColor = palette.adjusted(palette.high, settings.saturation, settings.intensity)
        val accentColor = palette.adjusted(palette.accent, settings.saturation, settings.intensity)

        // Accumulate 8 audio frames per new waterfall column for a dreamy, slow scroll.
        LaunchedEffect(frame.timestampNanos) {
            if (frame.timestampNanos == 0L) return@LaunchedEffect
            for (i in 0 until rows) {
                accum[i] += frame.bands.getOrElse(i) { 0f }
            }
            val count = accumCount.intValue + 1
            if (count < framesPerColumn) {
                accumCount.intValue = count
                return@LaunchedEffect
            }
            accumCount.intValue = 0

            for (y in 0 until rows) {
                bitmap.getPixels(rowPixels, 0, cols, 0, y, cols, 1)
                System.arraycopy(rowPixels, 1, rowPixels, 0, cols - 1)

                val bandIndex = (rows - 1 - y).coerceIn(0, rows - 1)
                val e = (accum[bandIndex] / framesPerColumn).coerceIn(0f, 1f)
                accum[bandIndex] = 0f

                val col = when {
                    e < 0.06f -> Color.Black
                    e < 0.28f -> lerp(Color.Black, lowColor, (e - 0.06f) / 0.22f)
                    e < 0.56f -> lerp(lowColor, midColor, (e - 0.28f) / 0.28f)
                    e < 0.80f -> lerp(midColor, highColor, (e - 0.56f) / 0.24f)
                    else -> lerp(highColor, accentColor, (e - 0.80f) / 0.20f)
                }
                rowPixels[cols - 1] = col.toArgb()
                bitmap.setPixels(rowPixels, 0, cols, 0, y, cols, 1)
            }
            lastShiftNs = System.nanoTime()
            tick.intValue++
        }

        // Smooth display-rate sub-pixel slide between column updates.
        LaunchedEffect(Unit) {
            while (true) {
                withFrameNanos {
                    val last = lastShiftNs
                    if (last > 0L) {
                        val elapsed = (System.nanoTime() - last).coerceAtLeast(0L)
                        subColOffset = (elapsed.toFloat() / expectedColumnIntervalNs.toFloat())
                            .coerceIn(0f, 1f)
                    }
                }
            }
        }

        val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }

        Canvas(modifier = modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val redraw = tick.intValue

            val colWidthPx = size.width / (cols - 1).coerceAtLeast(1)
            val drawWidth = (size.width + colWidthPx).roundToInt()
            val shiftX = -(subColOffset * colWidthPx).roundToInt()

            val topMargin = (size.height * 0.16f).roundToInt()
            val bottomMargin = (size.height * 0.06f).roundToInt()
            val drawHeight = (size.height.roundToInt() - topMargin - bottomMargin).coerceAtLeast(1)

            drawImage(
                image = imageBitmap,
                dstOffset = IntOffset(shiftX, topMargin),
                dstSize = IntSize(drawWidth, drawHeight),
                filterQuality = FilterQuality.High
            )
        }
    }
}
