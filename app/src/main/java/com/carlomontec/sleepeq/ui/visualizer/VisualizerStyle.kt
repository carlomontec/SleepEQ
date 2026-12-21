package com.carlomontec.sleepeq.ui.visualizer

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.carlomontec.sleepeq.audio.AudioFrame
import com.carlomontec.sleepeq.data.VisualizerSettings
import com.carlomontec.sleepeq.ui.theme.SleepPalette

/**
 * Contract for any visualizer style in SleepEQ.
 * Add new styles by implementing this interface and adding it to [VisualizerRegistry].
 */
interface VisualizerRenderer {
    val id: String
    val label: String

    @Composable
    fun Render(
        frame: AudioFrame,
        palette: SleepPalette,
        settings: VisualizerSettings,
        modifier: Modifier
    )
}

object VisualizerRegistry {
    val styles: List<VisualizerRenderer> = listOf(
        EqBandsVisualizer(),
        BreathingOrbVisualizer(),
        SoftWaveVisualizer(),
        SpectrogramVisualizer()
    )

    fun byId(id: String): VisualizerRenderer =
        styles.firstOrNull { it.id == id } ?: styles.first()
}
