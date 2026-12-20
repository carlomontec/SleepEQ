package com.carlomontec.sleepeq.scrobble

import android.content.Context
import android.os.SystemClock
import com.carlomontec.sleepeq.media.NowPlayingBus
import com.carlomontec.sleepeq.media.NowPlayingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ScrobbleUiStatus(
    val isConnected: Boolean = false,
    val enabled: Boolean = true,
    val username: String = "",
    val scrobbledCount: Int = 0,
    val queuedCount: Int = 0,
    val lastMessage: String = ""
)

/**
 * Observes [NowPlayingBus] inside [com.carlomontec.sleepeq.service.KeepAliveService],
 * so Last.fm scrobbling stays alive with the visualizer and cannot be killed separately by Xiaomi.
 *
 * Official Last.fm rule: scrobble after 50% of track length or 4 minutes (whichever comes first),
 * skipping tracks shorter than 30 seconds. Unknown duration falls back to 90s of active play.
 */
object ScrobbleTracker {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var store: LastFmStore? = null
    private var creds: LastFmCredentials = LastFmCredentials()
    private var watchJob: Job? = null
    private var tickJob: Job? = null

    private var currentTrack: NowPlayingState? = null
    private var trackStartEpochSec: Long = 0L
    private var playedMs: Long = 0L
    private var lastTickElapsedMs: Long = 0L
    private var hasScrobbledCurrent: Boolean = false
    private var nowPlayingSentForKey: String = ""
    private var scrobbledCount: Int = 0

    private val _status = MutableStateFlow(ScrobbleUiStatus())
    val status: StateFlow<ScrobbleUiStatus> = _status.asStateFlow()

    fun init(context: Context) {
        if (store == null) {
            store = LastFmStore(context.applicationContext)
            creds = store!!.loadCredentials()
            publishStatus("")
        }
    }

    fun getCredentials(): LastFmCredentials = creds

    fun start(context: Context) {
        init(context)
        if (watchJob?.isActive == true) return

        watchJob = scope.launch {
            NowPlayingBus.state.collect { incoming ->
                handleNowPlaying(incoming)
            }
        }
        tickJob = scope.launch {
            while (isActive) {
                delay(5000)
                accumulatePlayback()
                maybeScrobbleCurrent()
            }
        }
        flushQueue()
    }

    fun stop() {
        watchJob?.cancel()
        tickJob?.cancel()
        watchJob = null
        tickJob = null
    }

    suspend fun connect(
        context: Context,
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String
    ): LastFmResult<Unit> {
        init(context)
        return when (val res = LastFmClient.getMobileSession(apiKey, apiSecret, username, password)) {
            is LastFmResult.Failure -> {
                publishStatus(res.message)
                res
            }
            is LastFmResult.Success -> {
                creds = LastFmCredentials(
                    apiKey = apiKey.trim(),
                    apiSecret = apiSecret.trim(),
                    username = username.trim(),
                    sessionKey = res.value,
                    enabled = true
                )
                store?.saveCredentials(creds)
                publishStatus("connected")
                flushQueue()
                LastFmResult.Success(Unit)
            }
        }
    }

    fun toggleEnabled() {
        creds = creds.copy(enabled = !creds.enabled)
        store?.saveCredentials(creds)
        publishStatus(if (creds.enabled) "active" else "paused")
    }

    fun disconnect() {
        creds = creds.copy(sessionKey = "")
        store?.clearSession()
        publishStatus("disconnected")
    }

    fun retryQueue() {
        flushQueue()
    }

    private fun handleNowPlaying(incoming: NowPlayingState) {
        accumulatePlayback()
        val prev = currentTrack

        if (!incoming.hasTrack) {
            currentTrack = null
            lastTickElapsedMs = 0L
            return
        }

        val trackChanged = prev == null || prev.trackKey != incoming.trackKey
        if (trackChanged) {
            currentTrack = incoming
            trackStartEpochSec = System.currentTimeMillis() / 1000L
            playedMs = 0L
            hasScrobbledCurrent = false
            lastTickElapsedMs = if (incoming.isPlaying) SystemClock.elapsedRealtime() else 0L
            maybeSendNowPlaying(incoming)
        } else {
            currentTrack = incoming
            lastTickElapsedMs = if (incoming.isPlaying) SystemClock.elapsedRealtime() else 0L
            if (incoming.isPlaying && nowPlayingSentForKey != incoming.trackKey) {
                maybeSendNowPlaying(incoming)
            }
        }
    }

    private fun accumulatePlayback() {
        val track = currentTrack ?: return
        val now = SystemClock.elapsedRealtime()
        if (track.isPlaying && lastTickElapsedMs > 0L) {
            val delta = (now - lastTickElapsedMs).coerceIn(0L, 15_000L)
            playedMs += delta
        }
        lastTickElapsedMs = if (track.isPlaying) now else 0L
    }

    private fun maybeSendNowPlaying(track: NowPlayingState) {
        if (!creds.isConnected || !creds.enabled || !track.isPlaying) return
        val key = track.trackKey
        nowPlayingSentForKey = key
        scope.launch {
            val res = LastFmClient.updateNowPlaying(
                creds = creds,
                artist = track.artist,
                track = track.title,
                album = track.album,
                durationSec = (track.durationMs / 1000L).toInt()
            )
            if (res is LastFmResult.Success) {
                publishStatus("now playing")
            }
        }
    }

    private fun maybeScrobbleCurrent() {
        val track = currentTrack ?: return
        if (!creds.isConnected || !creds.enabled || hasScrobbledCurrent) return

        val durationMs = track.durationMs
        if (durationMs in 1..29_999L) return // Last.fm ignores < 30s tracks

        val thresholdMs = if (durationMs > 0L) {
            minOf(durationMs / 2L, 240_000L)
        } else {
            90_000L
        }

        if (playedMs < thresholdMs) return
        hasScrobbledCurrent = true

        val item = PendingScrobble(
            artist = track.artist,
            track = track.title,
            album = track.album,
            timestampEpochSec = trackStartEpochSec.coerceAtLeast(1L)
        )
        scope.launch {
            when (val res = LastFmClient.scrobble(creds, item)) {
                is LastFmResult.Success -> {
                    scrobbledCount++
                    publishStatus("scrobbled")
                    flushQueue()
                }
                is LastFmResult.Failure -> {
                    val queue = store?.loadQueue().orEmpty().toMutableList()
                    queue.add(item)
                    store?.saveQueue(queue)
                    publishStatus("queued (${res.message})")
                }
            }
        }
    }

    private fun flushQueue() {
        if (!creds.isConnected || !creds.enabled) return
        val localStore = store ?: return
        scope.launch {
            val existing = localStore.loadQueue()
            if (existing.isEmpty()) return@launch
            val remaining = mutableListOf<PendingScrobble>()
            var flushed = 0
            for (item in existing) {
                when (LastFmClient.scrobble(creds, item)) {
                    is LastFmResult.Success -> {
                        flushed++
                        scrobbledCount++
                    }
                    is LastFmResult.Failure -> remaining.add(item)
                }
            }
            localStore.saveQueue(remaining)
            if (flushed > 0) publishStatus("flushed $flushed")
        }
    }

    private fun publishStatus(message: String) {
        val queued = store?.loadQueue()?.size ?: 0
        _status.value = ScrobbleUiStatus(
            isConnected = creds.isConnected,
            enabled = creds.enabled,
            username = creds.username,
            scrobbledCount = scrobbledCount,
            queuedCount = queued,
            lastMessage = message
        )
    }
}
