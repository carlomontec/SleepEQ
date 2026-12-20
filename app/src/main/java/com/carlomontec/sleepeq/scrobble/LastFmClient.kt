package com.carlomontec.sleepeq.scrobble

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.TreeMap

sealed class LastFmResult<out T> {
    data class Success<T>(val value: T) : LastFmResult<T>()
    data class Failure(val message: String) : LastFmResult<Nothing>()
}

/**
 * Lightweight, zero-dependency Last.fm 2.0 HTTPS client.
 */
object LastFmClient {
    private const val ENDPOINT = "https://ws.audioscrobbler.com/2.0/"

    suspend fun getMobileSession(
        apiKey: String,
        apiSecret: String,
        username: String,
        password: String
    ): LastFmResult<String> = withContext(Dispatchers.IO) {
        val params = mapOf(
            "method" to "auth.getMobileSession",
            "api_key" to apiKey.trim(),
            "username" to username.trim(),
            "password" to password
        )
        when (val res = postSigned(params, apiSecret.trim())) {
            is LastFmResult.Failure -> res
            is LastFmResult.Success -> {
                val key = res.value.optJSONObject("session")?.optString("key").orEmpty()
                if (key.isNotBlank()) LastFmResult.Success(key)
                else LastFmResult.Failure("Missing session key in Last.fm response")
            }
        }
    }

    suspend fun updateNowPlaying(
        creds: LastFmCredentials,
        artist: String,
        track: String,
        album: String,
        durationSec: Int
    ): LastFmResult<Unit> = withContext(Dispatchers.IO) {
        val params = mutableMapOf(
            "method" to "track.updateNowPlaying",
            "api_key" to creds.apiKey,
            "sk" to creds.sessionKey,
            "artist" to artist,
            "track" to track
        )
        if (album.isNotBlank()) params["album"] = album
        if (durationSec > 0) params["duration"] = durationSec.toString()

        when (val res = postSigned(params, creds.apiSecret)) {
            is LastFmResult.Failure -> res
            is LastFmResult.Success -> LastFmResult.Success(Unit)
        }
    }

    suspend fun scrobble(
        creds: LastFmCredentials,
        item: PendingScrobble
    ): LastFmResult<Unit> = withContext(Dispatchers.IO) {
        val params = mutableMapOf(
            "method" to "track.scrobble",
            "api_key" to creds.apiKey,
            "sk" to creds.sessionKey,
            "artist" to item.artist,
            "track" to item.track,
            "timestamp" to item.timestampEpochSec.toString()
        )
        if (item.album.isNotBlank()) params["album"] = item.album

        when (val res = postSigned(params, creds.apiSecret)) {
            is LastFmResult.Failure -> res
            is LastFmResult.Success -> LastFmResult.Success(Unit)
        }
    }

    private fun postSigned(
        rawParams: Map<String, String>,
        apiSecret: String
    ): LastFmResult<JSONObject> {
        val signed = TreeMap<String, String>(rawParams)
        signed["api_sig"] = sign(signed, apiSecret)
        signed["format"] = "json"

        val body = signed.entries.joinToString("&") { (k, v) ->
            "${encode(k)}=${encode(v)}"
        }

        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 8000
            readTimeout = 8000
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        }

        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(body)
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: return LastFmResult.Failure("HTTP $code: invalid response")

            if (json.has("error")) {
                val msg = json.optString("message", "Last.fm error ${json.optInt("error")}")
                LastFmResult.Failure(msg)
            } else if (code in 200..299) {
                LastFmResult.Success(json)
            } else {
                LastFmResult.Failure("HTTP $code")
            }
        } catch (e: Exception) {
            LastFmResult.Failure(e.message ?: "Network error")
        } finally {
            conn.disconnect()
        }
    }

    private fun sign(sortedParams: TreeMap<String, String>, secret: String): String {
        val sb = StringBuilder()
        for ((k, v) in sortedParams) {
            sb.append(k).append(v)
        }
        sb.append(secret)
        val digest = MessageDigest.getInstance("MD5").digest(sb.toString().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
