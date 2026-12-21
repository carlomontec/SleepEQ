package com.carlomontec.sleepeq.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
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

data class AudioInputOption(
    val id: String,
    val label: String,
    val deviceType: Int? = null,
    val deviceId: Int? = null
)

/**
 * Captures live audio and publishes smoothed [AudioFrame] updates.
 * Defaults to pinning [AudioDeviceInfo.TYPE_BUILTIN_MIC] so sending audio out over USB-C
 * never hijacks microphone capture onto the USB device.
 */
object MicAudioEngine {
    const val INPUT_BUILTIN_MIC = "builtin"
    const val INPUT_SYSTEM_AUTO = "auto"

    private const val SAMPLE_RATE = 44100
    private const val FFT_SIZE = 1024

    private val _frames = MutableStateFlow(AudioFrame())
    val frames: StateFlow<AudioFrame> = _frames.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _availableInputs = MutableStateFlow<List<AudioInputOption>>(defaultOptions())
    val availableInputs: StateFlow<List<AudioInputOption>> = _availableInputs.asStateFlow()

    private val _activeInputLabel = MutableStateFlow("built-in mic")
    val activeInputLabel: StateFlow<String> = _activeInputLabel.asStateFlow()

    private var appContext: Context? = null
    private var selectedInputId: String = INPUT_BUILTIN_MIC
    private var activeRecorder: AudioRecord? = null
    private var deviceCallback: AudioDeviceCallback? = null
    private var captureJob: Job? = null
    private val scope = CoroutineScope(Dispatchers.Default)

    private fun defaultOptions(): List<AudioInputOption> = listOf(
        AudioInputOption(INPUT_BUILTIN_MIC, "built-in mic", AudioDeviceInfo.TYPE_BUILTIN_MIC),
        AudioInputOption(INPUT_SYSTEM_AUTO, "system auto", null)
    )

    fun refreshInputs(context: Context) {
        appContext = context.applicationContext
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val devices = am.getDevices(AudioManager.GET_DEVICES_INPUTS)
        val options = mutableListOf(
            AudioInputOption(INPUT_BUILTIN_MIC, "built-in mic", AudioDeviceInfo.TYPE_BUILTIN_MIC),
            AudioInputOption(INPUT_SYSTEM_AUTO, "system auto", null)
        )
        devices.forEach { dev ->
            if (dev.type == AudioDeviceInfo.TYPE_BUILTIN_MIC) return@forEach
            val typeName = when (dev.type) {
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_ACCESSORY -> "usb"
                AudioDeviceInfo.TYPE_WIRED_HEADSET -> "wired"
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> "bt"
                else -> return@forEach
            }
            val label = buildString {
                append(typeName)
                val product = dev.productName?.toString()?.trim().orEmpty()
                if (product.isNotBlank() && product.length <= 18) {
                    append(": ").append(product.lowercase())
                }
            }
            options.add(
                AudioInputOption(
                    id = "dev_${dev.id}",
                    label = label,
                    deviceType = dev.type,
                    deviceId = dev.id
                )
            )
        }
        _availableInputs.value = options
    }

    fun setInput(context: Context, inputId: String) {
        selectedInputId = inputId
        refreshInputs(context)
        applyPreferredDevice(context, activeRecorder)
    }

    @SuppressLint("MissingPermission")
    fun start(context: Context, inputId: String = selectedInputId) {
        appContext = context.applicationContext
        selectedInputId = inputId
        refreshInputs(context)
        registerDeviceCallback(context.applicationContext)

        if (captureJob?.isActive == true) {
            applyPreferredDevice(context.applicationContext, activeRecorder)
            return
        }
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

            activeRecorder = recorder
            applyPreferredDevice(context.applicationContext, recorder)

            val processor = FftProcessor(
                fftSize = FFT_SIZE,
                sampleRateHz = SAMPLE_RATE,
                bandCount = AudioFrame.DEFAULT_BAND_COUNT
            )
            val buffer = ShortArray(FFT_SIZE)

            try {
                recorder.startRecording()
                // Re-apply after startRecording for OEMs (Xiaomi/Pixel) that route USB on start.
                applyPreferredDevice(context.applicationContext, recorder)
                while (isActive) {
                    val read = recorder.read(buffer, 0, FFT_SIZE)
                    if (read > 0) {
                        _frames.value = processor.process(buffer, read)
                    } else {
                        delay(16)
                    }
                }
            } finally {
                if (activeRecorder === recorder) activeRecorder = null
                runCatching { recorder.stop() }
                recorder.release()
                _isRunning.value = false
            }
        }
    }

    fun stop() {
        unregisterDeviceCallback()
        captureJob?.cancel()
        captureJob = null
        activeRecorder = null
        _isRunning.value = false
    }

    private fun applyPreferredDevice(context: Context, recorder: AudioRecord?) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val inputs = am.getDevices(AudioManager.GET_DEVICES_INPUTS)

        val chosen: AudioDeviceInfo? = when {
            selectedInputId == INPUT_SYSTEM_AUTO -> null
            selectedInputId == INPUT_BUILTIN_MIC ->
                inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
            selectedInputId.startsWith("dev_") -> {
                val targetId = selectedInputId.removePrefix("dev_").toIntOrNull()
                inputs.firstOrNull { it.id == targetId }
                    ?: inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
            }
            else -> inputs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
        }

        if (recorder != null) {
            runCatching { recorder.setPreferredDevice(chosen) }
        }

        _activeInputLabel.value = when {
            selectedInputId == INPUT_SYSTEM_AUTO -> "system auto"
            chosen?.type == AudioDeviceInfo.TYPE_BUILTIN_MIC -> "built-in mic"
            chosen != null -> _availableInputs.value
                .firstOrNull { it.deviceId == chosen.id }?.label ?: "external mic"
            else -> "built-in mic"
        }
    }

    private fun registerDeviceCallback(context: Context) {
        if (deviceCallback != null) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val cb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                refreshInputs(context)
                applyPreferredDevice(context, activeRecorder)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                refreshInputs(context)
                applyPreferredDevice(context, activeRecorder)
            }
        }
        deviceCallback = cb
        am.registerAudioDeviceCallback(cb, null)
    }

    private fun unregisterDeviceCallback() {
        val cb = deviceCallback ?: return
        val am = appContext?.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        runCatching { am?.unregisterAudioDeviceCallback(cb) }
        deviceCallback = null
    }
}
