package com.carlomontec.sleepeq.audio

/**
 * Immutable snapshot consumed by every pluggable visualizer style.
 * Extending the app with new visualizers (waves, radial rings, particles, aurora)
 * only requires implementing [com.carlomontec.sleepeq.ui.visualizer.VisualizerRenderer]
 * against this shared frame contract.
 */
data class AudioFrame(
    val bands: FloatArray = FloatArray(DEFAULT_BAND_COUNT),
    val peaks: FloatArray = FloatArray(DEFAULT_BAND_COUNT),
    val rms: Float = 0f,
    val bass: Float = 0f,
    val mid: Float = 0f,
    val treble: Float = 0f,
    val timestampNanos: Long = 0L,
    val hasSignal: Boolean = false
) {
    companion object {
        const val DEFAULT_BAND_COUNT = 24
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AudioFrame) return false
        return timestampNanos == other.timestampNanos &&
            rms == other.rms &&
            hasSignal == other.hasSignal &&
            bands.contentEquals(other.bands) &&
            peaks.contentEquals(other.peaks)
    }

    override fun hashCode(): Int {
        var result = bands.contentHashCode()
        result = 31 * result + peaks.contentHashCode()
        result = 31 * result + rms.hashCode()
        result = 31 * result + timestampNanos.hashCode()
        return result
    }
}
