package com.music.bitchord.data.scrobbling

import com.music.bitchord.BuildConfig
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

internal object LastFmBackend {
    private const val SESSION_PREFIX = "alc_"
    private val jsonType = "application/json".toMediaType()
    private val client by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }
    private val origin by lazy {
        val url = runCatching { URI(BuildConfig.LASTFM_BACKEND_URL) }.getOrNull()
        url?.takeIf {
            it.host != null && it.userInfo == null && it.query == null && it.fragment == null &&
                (it.scheme == "https" || (BuildConfig.FLAVOR == "dev" && it.scheme == "http"))
        }?.toString()?.trimEnd('/')
    }

    val isConfigured: Boolean get() = origin != null

    fun manages(session: String?): Boolean = session?.startsWith(SESSION_PREFIX) == true

    data class Attempt(val id: String, val authorizationUrl: String)
    data class Connection(val session: String, val username: String, val paused: Boolean)

    suspend fun start(): Attempt {
        val response = send("/v1/connect/start", "POST")
        val page = URI(response.getString("authorizationUrl"))
        require(page.userInfo == null && page.host != null)
        require(
            (page.scheme == "https" && page.host == "www.last.fm" && page.path == "/api/auth/") ||
                (BuildConfig.FLAVOR == "dev" && page.scheme == "http" &&
                    page.host == URI(requireNotNull(origin)).host),
        )
        return Attempt(response.getString("attempt"), page.toString())
    }

    suspend fun finish(attempt: Attempt): Connection? {
        val response = send("/v1/connect/finish", "POST", JSONObject().put("attempt", attempt.id))
        if (response.optBoolean("pending")) return null
        val session = response.getString("session")
        check(manages(session))
        return Connection(session, response.getString("username"), response.getBoolean("paused"))
    }

    suspend fun pause(session: String, paused: Boolean) {
        if (manages(session)) {
            try {
                send("/v1/session/pause", "POST", JSONObject().put("paused", paused), session)
            } catch (error: LastFM.LastFmException) {
                if (error.code == 401) clearConnection(session)
                throw error
            }
        }
        if (AppSettings.lastfmSessionKey.value == session) {
            AppSettings.setLastfmScrobbleEnabled(!paused)
            if (!paused) {
                AppSettings.setLastfmEnabled(true)
                ScrobbleRetry.flushAsync()
            }
        }
    }

    suspend fun disconnect(session: String) {
        if (manages(session)) {
            try {
                send("/v1/session", "DELETE", session = session)
            } catch (error: LastFM.LastFmException) {
                if (error.code != 401) throw error
            }
        }
        clearConnection(session)
    }

    private fun clearConnection(session: String) {
        if (AppSettings.lastfmSessionKey.value != session) return
        AppSettings.setLastfmEnabled(false)
        AppSettings.setLastfmScrobbleEnabled(false)
        AppSettings.setLastfmSessionKey("")
        AppSettings.setLastfmUsername("")
    }

    suspend fun submit(
        session: String,
        artist: String,
        track: String,
        album: String?,
        trackNumber: Int?,
        duration: Int?,
        timestamp: Long? = null,
    ) {
        if (AppSettings.lastfmSessionKey.value != session || !AppSettings.lastfmEnabled.value ||
            !AppSettings.lastfmScrobbleEnabled.value
        ) {
            throw LastFM.LastFmException(409, "Last.fm scrobbling is paused or disconnected")
        }
        val payload = JSONObject().put("artist", artist).put("track", track).apply {
            album?.takeIf(String::isNotBlank)?.let { put("album", it) }
            trackNumber?.takeIf { it > 0 }?.let { put("trackNumber", it) }
            duration?.takeIf { it > 0 }?.let { put("duration", it) }
            timestamp?.let { put("timestamp", it) }
        }
        val response = try {
            send(if (timestamp == null) "/v1/now-playing" else "/v1/scrobble", "POST", payload, session)
        } catch (error: LastFM.LastFmException) {
            if (error.code == 401) clearConnection(session)
            throw error
        }
        if (!response.optBoolean("accepted")) {
            throw LastFM.LastFmException(422, "Last.fm ignored this submission")
        }
    }

    private suspend fun send(
        path: String,
        method: String,
        payload: JSONObject? = null,
        session: String? = null,
    ): JSONObject = withContext(Dispatchers.IO) {
        val base = origin ?: throw LastFM.LastFmException(400, "Last.fm backend is not configured")
        val builder = Request.Builder().url(base + path)
        session?.let { builder.header("Authorization", "Bearer $it") }
        val body = if (method == "POST") (payload?.toString() ?: "{}").toRequestBody(jsonType) else null
        client.newCall(builder.method(method, body).build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw LastFM.LastFmException(response.code, "Last.fm backend returned HTTP " + response.code)
            }
            JSONObject(response.body.string())
        }
    }
}
