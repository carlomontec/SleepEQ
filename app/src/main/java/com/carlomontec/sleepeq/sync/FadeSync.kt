package com.carlomontec.sleepeq.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SyncFadePhase {
    IDLE,
    HOLDING,
    FADING,
    COMPLETED
}

data class FadeSyncState(
    val phase: SyncFadePhase = SyncFadePhase.IDLE,
    val factor: Float = 1f,
    val remainingMs: Long = 0L,
    val totalMs: Long = 0L
) {
    val isActive: Boolean get() = phase == SyncFadePhase.HOLDING || phase == SyncFadePhase.FADING
    val timeFraction: Float
        get() = if (totalMs > 0L) (remainingMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f) else 0f
}

object FadeSyncBus {
    const val ACTION_FADE_PROGRESS = "com.carlomontec.volumefader.FADE_PROGRESS"
    const val VOLUME_FADER_PACKAGE = "com.carlomontec.volumefader"

    private val _state = MutableStateFlow(FadeSyncState())
    val state: StateFlow<FadeSyncState> = _state.asStateFlow()

    fun update(newState: FadeSyncState) {
        _state.value = newState
    }

    fun reset() {
        _state.value = FadeSyncState()
    }
}

/**
 * Listens for local fade-progress broadcasts emitted by VolumeFader.
 * Requires zero permissions and keeps both apps completely decoupled.
 */
class FadeSyncReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action != FadeSyncBus.ACTION_FADE_PROGRESS) return
        val phaseRaw = intent.getStringExtra("phase") ?: "idle"
        val phase = when (phaseRaw) {
            "holding" -> SyncFadePhase.HOLDING
            "fading" -> SyncFadePhase.FADING
            "completed" -> SyncFadePhase.COMPLETED
            else -> SyncFadePhase.IDLE
        }
        val factor = intent.getFloatExtra("factor", 1f).coerceIn(0f, 1f)
        val remainingMs = intent.getLongExtra("remaining_ms", 0L).coerceAtLeast(0L)
        val totalMs = intent.getLongExtra("total_ms", 0L).coerceAtLeast(0L)

        FadeSyncBus.update(
            FadeSyncState(
                phase = phase,
                factor = if (phase == SyncFadePhase.IDLE) 1f else factor,
                remainingMs = remainingMs,
                totalMs = totalMs
            )
        )
    }
}
