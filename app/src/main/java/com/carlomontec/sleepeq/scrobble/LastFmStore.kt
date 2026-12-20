package com.carlomontec.sleepeq.scrobble

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class LastFmCredentials(
    val apiKey: String = "",
    val apiSecret: String = "",
    val username: String = "",
    val sessionKey: String = "",
    val enabled: Boolean = true
) {
    val isConnected: Boolean
        get() = apiKey.isNotBlank() && apiSecret.isNotBlank() && sessionKey.isNotBlank()
}

data class PendingScrobble(
    val artist: String,
    val track: String,
    val album: String,
    val timestampEpochSec: Long
)

/**
 * Persists Last.fm session credentials (never storing the user's password)
 * and the offline retry queue for failed scrobbles.
 */
class LastFmStore(context: Context) {
    private val prefs = context.getSharedPreferences("sleepeq_lastfm", Context.MODE_PRIVATE)

    fun loadCredentials(): LastFmCredentials = LastFmCredentials(
        apiKey = prefs.getString("api_key", "") ?: "",
        apiSecret = prefs.getString("api_secret", "") ?: "",
        username = prefs.getString("username", "") ?: "",
        sessionKey = prefs.getString("session_key", "") ?: "",
        enabled = prefs.getBoolean("enabled", true)
    )

    fun saveCredentials(creds: LastFmCredentials) {
        prefs.edit()
            .putString("api_key", creds.apiKey.trim())
            .putString("api_secret", creds.apiSecret.trim())
            .putString("username", creds.username.trim())
            .putString("session_key", creds.sessionKey.trim())
            .putBoolean("enabled", creds.enabled)
            .apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove("session_key")
            .apply()
    }

    fun loadQueue(): List<PendingScrobble> {
        val raw = prefs.getString("pending_queue", "[]") ?: "[]"
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val items = ArrayList<PendingScrobble>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val artist = obj.optString("artist")
            val track = obj.optString("track")
            val ts = obj.optLong("ts")
            if (artist.isNotBlank() && track.isNotBlank() && ts > 0L) {
                items.add(
                    PendingScrobble(
                        artist = artist,
                        track = track,
                        album = obj.optString("album"),
                        timestampEpochSec = ts
                    )
                )
            }
        }
        return items
    }

    fun saveQueue(items: List<PendingScrobble>) {
        val arr = JSONArray()
        items.takeLast(200).forEach { item ->
            arr.put(
                JSONObject()
                    .put("artist", item.artist)
                    .put("track", item.track)
                    .put("album", item.album)
                    .put("ts", item.timestampEpochSec)
            )
        }
        prefs.edit().putString("pending_queue", arr.toString()).apply()
    }
}
