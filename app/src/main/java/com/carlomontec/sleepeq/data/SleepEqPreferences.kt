package com.carlomontec.sleepeq.data

import android.content.Context

data class VisualizerSettings(
    val paletteId: String = "ember",
    val styleId: String = "eq_bands",
    val intensity: Float = 0.65f,
    val saturation: Float = 0.55f,
    val showMirrorReflection: Boolean = true,
    val colorDriftEnabled: Boolean = true,
    val audioInputId: String = "builtin"
)

class SleepEqPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("sleepeq_prefs", Context.MODE_PRIVATE)

    fun load(): VisualizerSettings = VisualizerSettings(
        paletteId = prefs.getString("palette_id", "ember") ?: "ember",
        styleId = prefs.getString("style_id", "eq_bands") ?: "eq_bands",
        intensity = prefs.getFloat("intensity", 0.65f),
        saturation = prefs.getFloat("saturation", 0.55f),
        showMirrorReflection = prefs.getBoolean("show_reflection", true),
        colorDriftEnabled = prefs.getBoolean("color_drift", true),
        audioInputId = prefs.getString("audio_input_id", "builtin") ?: "builtin"
    )

    fun save(settings: VisualizerSettings) {
        prefs.edit()
            .putString("palette_id", settings.paletteId)
            .putString("style_id", settings.styleId)
            .putFloat("intensity", settings.intensity)
            .putFloat("saturation", settings.saturation)
            .putBoolean("show_reflection", settings.showMirrorReflection)
            .putBoolean("color_drift", settings.colorDriftEnabled)
            .putString("audio_input_id", settings.audioInputId)
            .apply()
    }
}
