package com.carlomontec.sleepeq.media

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Reads active media sessions (Tidal first, or any active player) via MediaSessionManager
 * and publishes track title/artist/playback state to [NowPlayingBus].
 */
class MediaNotificationListener : NotificationListenerService() {

    private var sessionManager: MediaSessionManager? = null
    private var activeController: MediaController? = null

    private val sessionsChangedListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            selectController(controllers.orEmpty())
        }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) {
            publishFrom(activeController)
        }

        override fun onPlaybackStateChanged(state: PlaybackState?) {
            publishFrom(activeController)
        }

        override fun onSessionDestroyed() {
            refreshSessions()
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        sessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        val component = ComponentName(this, MediaNotificationListener::class.java)
        runCatching {
            sessionManager?.addOnActiveSessionsChangedListener(sessionsChangedListener, component)
        }
        refreshSessions()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn?.packageName?.contains("tidal", ignoreCase = true) == true || activeController == null) {
            refreshSessions()
        }
    }

    override fun onListenerDisconnected() {
        runCatching { sessionManager?.removeOnActiveSessionsChangedListener(sessionsChangedListener) }
        detachController()
        super.onListenerDisconnected()
    }

    private fun refreshSessions() {
        val component = ComponentName(this, MediaNotificationListener::class.java)
        val controllers = runCatching {
            sessionManager?.getActiveSessions(component)
        }.getOrNull().orEmpty()
        selectController(controllers)
    }

    private fun selectController(controllers: List<MediaController>) {
        if (controllers.isEmpty()) {
            detachController()
            NowPlayingBus.clear()
            return
        }

        // Prefer Tidal when playing or present, then any actively playing session, then first.
        val chosen = controllers.firstOrNull {
            it.packageName.contains("tidal", ignoreCase = true) && isPlaying(it)
        } ?: controllers.firstOrNull {
            isPlaying(it)
        } ?: controllers.firstOrNull {
            it.packageName.contains("tidal", ignoreCase = true)
        } ?: controllers.first()

        if (activeController?.sessionToken != chosen.sessionToken) {
            detachController()
            activeController = chosen
            chosen.registerCallback(controllerCallback)
        }
        publishFrom(chosen)
    }

    private fun detachController() {
        activeController?.let { runCatching { it.unregisterCallback(controllerCallback) } }
        activeController = null
    }

    private fun isPlaying(controller: MediaController): Boolean {
        val state = controller.playbackState?.state ?: return false
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING
    }

    private fun publishFrom(controller: MediaController?) {
        if (controller == null) {
            NowPlayingBus.clear()
            return
        }
        val meta = controller.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: ""
        val artist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val album = meta?.getString(MediaMetadata.METADATA_KEY_ALBUM) ?: ""
        val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L

        NowPlayingBus.update(
            NowPlayingState(
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs.coerceAtLeast(0L),
                sourcePackage = controller.packageName,
                isPlaying = isPlaying(controller)
            )
        )
    }

    companion object {
        fun isAccessEnabled(context: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            return flat.contains(context.packageName)
        }
    }
}
