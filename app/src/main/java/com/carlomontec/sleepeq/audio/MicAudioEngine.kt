package com.carlomontec.sleepeq.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Captures live microphone audio and publishes smoothed [AudioFrame] updates.
 * Kept deliberately decoupled from the UI so future audio sources (e.g., Visualizer
 * session 0, AudioPlaybackCapture, or network stream) can swap in behind the same flow.
 */
object MicAudioEngine {
    private const val SAMPLE_RATE = 44100
    private const val FFT_SIZE = 1024

    private val _frames = MutableStateFlow(AudioFrame())
    val frames: StateFlow<AudioFrame> = _frames.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private var captureJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    @SuppressLint("MissingPermission")
    fun start() {
        if (captureJob?.isActive == true) return
        _isRunning.value = true

        captureJob = scope.launch {
            val minBuf = AudioRecord.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(FFT_SIZE * 2)

            val recorder = runCatching {
                AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf * 2
                )
            }.getOrNull()

            if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder?.release()
                _isRunning.value = false
                return@launch
            }

            val processor = FftProcessor(
                fftSize = FFT_SIZE,
                sampleRateHz = SAMPLE_RATE,
                bandCount = AudioFrame.DEFAULT_BAND_COUNT
            )
            val buffer = ShortArray(FFT_SIZE)

            try {
                recorder.startRecording()
                while (isActive) {
                    val read = recorder.read(buffer, 0, FFT_SIZE)
                    if (read > 0) {
                        _frames.value = processor.process(buffer, read)
                    } else {
                        delay(16)
                    }
                }
            } finally {
                runCatching { recorder.stop() }
                recorder.release()
                _isRunning.value = false
            }
        }
    }

    fun stop() {
        captureJob?.cancel()
        captureJob = null
        _isRunning.value = false
    }
}
