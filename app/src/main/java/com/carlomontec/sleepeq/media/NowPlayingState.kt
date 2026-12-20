package com.carlomontec.sleepeq.media

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NowPlayingState(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val durationMs: Long = 0L,
    val sourcePackage: String = "",
    val isPlaying: Boolean = false
) {
    val hasTrack: Boolean get() = title.isNotBlank() && artist.isNotBlank()
    val trackKey: String get() = "${artist.trim().lowercase()}::${title.trim().lowercase()}"
}

/**
 * Shared live track state read from [MediaNotificationListener].
 * Observed by both the OLED UI and [com.carlomontec.sleepeq.scrobble.ScrobbleTracker].
 */
object NowPlayingBus {
    private val _state = MutableStateFlow(NowPlayingState())
    val state: StateFlow<NowPlayingState> = _state.asStateFlow()

    fun update(newState: NowPlayingState) {
        _state.value = newState
    }

    fun clear() {
        _state.value = NowPlayingState()
    }
}
