package com.carlomontec.sleepeq.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin Cooley-Tukey radix-2 FFT with:
 * - Hann windowing
 * - Logarithmic frequency binning (so bass, mids, and highs look balanced for music)
 * - Gentle adaptive auto-gain (so quiet bedside music still breathes softly)
 * - Asymmetric attack/release smoothing + slow floating peak dots
 */
class FftProcessor(
    private val fftSize: Int = 1024,
    private val sampleRateHz: Int = 44100,
    private val bandCount: Int = AudioFrame.DEFAULT_BAND_COUNT
) {
    init {
        require(fftSize and (fftSize - 1) == 0) { "fftSize must be a power of 2" }
    }

    private val real = DoubleArray(fftSize)
    private val imag = DoubleArray(fftSize)
    private val window = DoubleArray(fftSize) { i ->
        0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))
    }
    private val magnitudes = DoubleArray(fftSize / 2)
    private val rawBands = FloatArray(bandCount)
    private val smoothedBands = FloatArray(bandCount)
    private val peaks = FloatArray(bandCount)

    private var adaptiveCeiling = 0.08f
    private val minFreqHz = 45.0
    private val maxFreqHz = 14000.0
    private val bandEdges: IntArray = computeLogBandEdges()

    private fun computeLogBandEdges(): IntArray {
        val nyquist = sampleRateHz / 2.0
        val maxBin = fftSize / 2 - 1
        val edges = IntArray(bandCount + 1)
        val ratio = maxFreqHz / minFreqHz
        for (i in 0..bandCount) {
            val frac = i.toDouble() / bandCount
            val freq = (minFreqHz * ratio.pow(frac)).coerceAtMost(nyquist)
            val bin = (freq * fftSize / sampleRateHz).toInt().coerceIn(1, maxBin)
            edges[i] = if (i > 0 && bin <= edges[i - 1]) (edges[i - 1] + 1).coerceAtMost(maxBin) else bin
        }
        return edges
    }

    fun process(pcmSamples: ShortArray, sampleCount: Int): AudioFrame {
        val n = minOf(sampleCount, fftSize)
        var sumSq = 0.0
        for (i in 0 until fftSize) {
            val s = if (i < n) pcmSamples[i] / 32768.0 else 0.0
            sumSq += s * s
            real[i] = s * window[i]
            imag[i] = 0.0
        }
        val rms = sqrt(sumSq / n.coerceAtLeast(1)).toFloat()

        fftInPlace(real, imag)

        val half = fftSize / 2
        val norm = 2.0 / fftSize
        for (i in 0 until half) {
            magnitudes[i] = sqrt(real[i] * real[i] + imag[i] * imag[i]) * norm
        }

        // Map bins into perceptual log bands with mild high-frequency tilt so treble stays visible.
        var frameMax = 0f
        for (b in 0 until bandCount) {
            val start = bandEdges[b]
            val end = maxOf(bandEdges[b + 1], start + 1).coerceAtMost(half)
            var sum = 0.0
            var count = 0
            for (k in start until end) {
                sum += magnitudes[k]
                count++
            }
            val avg = if (count > 0) (sum / count).toFloat() else 0f
            val tilt = 1f + (b.toFloat() / bandCount) * 2.4f
            val compressed = ln(1f + avg * tilt * 35f) / ln(1f + 35f)
            rawBands[b] = compressed
            if (compressed > frameMax) frameMax = compressed
        }

        // Gentle auto-gain so quiet bedside volume remains expressive without jumping on silence.
        val floor = 0.06f
        val targetCeiling = maxOf(frameMax, floor)
        adaptiveCeiling = if (targetCeiling > adaptiveCeiling) {
            adaptiveCeiling * 0.90f + targetCeiling * 0.10f
        } else {
            adaptiveCeiling * 0.992f + targetCeiling * 0.008f
        }

        val safeCeiling = adaptiveCeiling.coerceAtLeast(floor)
        val hasSignal = rms > 0.0018f

        var bassSum = 0f
        var midSum = 0f
        var trebleSum = 0f
        val bassEnd = bandCount / 3
        val midEnd = (bandCount * 2) / 3

        for (b in 0 until bandCount) {
            val normalized = if (hasSignal) (rawBands[b] / safeCeiling).coerceIn(0f, 1f) else 0f
            val prev = smoothedBands[b]
            // Soft attack & dreamy release tailored for falling asleep.
            smoothedBands[b] = if (normalized > prev) {
                prev * 0.42f + normalized * 0.58f
            } else {
                prev * 0.86f + normalized * 0.14f
            }
            peaks[b] = maxOf(smoothedBands[b], peaks[b] - 0.007f).coerceIn(0f, 1f)

            when {
                b < bassEnd -> bassSum += smoothedBands[b]
                b < midEnd -> midSum += smoothedBands[b]
                else -> trebleSum += smoothedBands[b]
            }
        }

        return AudioFrame(
            bands = smoothedBands.copyOf(),
            peaks = peaks.copyOf(),
            rms = rms.coerceIn(0f, 1f),
            bass = (bassSum / bassEnd.coerceAtLeast(1)).coerceIn(0f, 1f),
            mid = (midSum / (midEnd - bassEnd).coerceAtLeast(1)).coerceIn(0f, 1f),
            treble = (trebleSum / (bandCount - midEnd).coerceAtLeast(1)).coerceIn(0f, 1f),
            timestampNanos = System.nanoTime(),
            hasSignal = hasSignal
        )
    }

    private fun fftInPlace(re: DoubleArray, im: DoubleArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val angle = -2.0 * PI / len
            val wLenRe = cos(angle)
            val wLenIm = sin(angle)
            var i = 0
            while (i < n) {
                var wRe = 1.0
                var wIm = 0.0
                val half = len / 2
                for (k in 0 until half) {
                    val uRe = re[i + k]
                    val uIm = im[i + k]
                    val vRe = re[i + k + half] * wRe - im[i + k + half] * wIm
                    val vIm = re[i + k + half] * wIm + im[i + k + half] * wRe
                    re[i + k] = uRe + vRe
                    im[i + k] = uIm + vIm
                    re[i + k + half] = uRe - vRe
                    im[i + k + half] = uIm - vIm
                    val nextWRe = wRe * wLenRe - wIm * wLenIm
                    wIm = wRe * wLenIm + wIm * wLenRe
                    wRe = nextWRe
                }
                i += len
            }
            len = len shl 1
        }
    }
}
