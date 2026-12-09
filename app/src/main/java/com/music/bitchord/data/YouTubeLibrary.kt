package com.music.bitchord.data

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.Scope
import com.music.bitchord.data.backup.DriveAuth
import com.music.bitchord.data.backup.await
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.ContinuationPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException

/** Play services selects the OAuth client registered for this package and signing certificate. */
internal object YouTubeLibrary {
    const val PLAYLIST_PREFIX = "youtube:playlist:"
    private const val ACCOUNT_TYPE = "com.google"
    private const val PREFS = "allcue_youtube_connection"
    private const val ACCOUNT = "account"
    private const val CHANNEL_ID = "channel_id"
    private const val CHANNEL_TITLE = "channel_title"
    private const val CHANNEL_IMAGE = "channel_image"
    private val scopes = listOf(Scope("https://www.googleapis.com/auth/youtube.readonly"))
    private val emailScope = Scope("https://www.googleapis.com/auth/userinfo.email")
    private val api = "https://www.googleapis.com/youtube/v3/".toHttpUrl()

    sealed interface Authorization {
        data class Granted(val token: String, val account: String?) : Authorization
        data class Consent(val intent: PendingIntent) : Authorization
    }

    data class Playlist(
        val id: String,
        val title: String,
        val thumbnailUrl: String? = null,
        val itemCount: Int? = null,
    )

    data class Channel(val id: String, val title: String, val thumbnailUrl: String?)

    data class Track(
        val id: String?,
        val videoId: String?,
        val title: String?,
        val owner: String?,
        val thumbnailUrl: String?,
        val addedAt: Long?,
    ) {
        fun toPlayableSong(): Song? {
            val idToPlay = videoId ?: return null
            val name = title ?: return null
            if (name == "Deleted video" || name == "Private video") return null
            return Song(
                videoId = idToPlay,
                setVideoId = id,
                title = name,
                artist = owner.orEmpty(),
                thumbnailUrl = thumbnailUrl,
                localDateAddedSeconds = addedAt,
            )
        }
    }
    class PlaylistEntriesUnavailable : IOException("YouTube reported entries but returned none")
    class ApiFailure(val status: Int) : IOException("YouTube API HTTP ${status}")

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun connectedAccount(context: Context): String? = prefs(context).getString(ACCOUNT, null)

    fun accountChanges(context: Context) = callbackFlow<String?> {
        val preferences = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == ACCOUNT) trySend(connectedAccount(context))
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        trySend(connectedAccount(context))
        awaitClose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun rememberAccount(context: Context, account: String) {
        val preferences = prefs(context)
        synchronized(this) {
            preferences.edit().putString(ACCOUNT, account).apply {
                if (preferences.getString(ACCOUNT, null) != account) {
                    remove(CHANNEL_ID).remove(CHANNEL_TITLE).remove(CHANNEL_IMAGE)
                }
            }.apply()
        }
    }

    fun connectedChannel(context: Context, account: String): Channel? = synchronized(this) {
        val preferences = prefs(context)
        if (preferences.getString(ACCOUNT, null) != account) return@synchronized null
        val id = preferences.getString(CHANNEL_ID, null) ?: return@synchronized null
        val title = preferences.getString(CHANNEL_TITLE, null) ?: return@synchronized null
        Channel(id, title, preferences.getString(CHANNEL_IMAGE, null))
    }

    fun rememberChannel(context: Context, account: String, channel: Channel) = synchronized(this) {
        val preferences = prefs(context)
        if (preferences.getString(ACCOUNT, null) == account) {
            preferences.edit()
                .putString(CHANNEL_ID, channel.id)
                .putString(CHANNEL_TITLE, channel.title)
                .putString(CHANNEL_IMAGE, channel.thumbnailUrl)
                .apply()
        }
    }

    suspend fun authorize(context: Context, account: String? = null): Authorization {
        val request = AuthorizationRequest.builder()
            .setOptOutIncludingGrantedScopes(true)
            .apply {
                if (account == null) {
                    setRequestedScopes(scopes + emailScope)
                    setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
                } else {
                    setRequestedScopes(scopes)
                    setAccount(Account(account, ACCOUNT_TYPE))
                }
            }
            .build()
        return Identity.getAuthorizationClient(context).authorize(request).await().toAuthorization()
    }

    fun fromConsent(context: Context, result: Intent?): Authorization.Granted =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(result)
            .toAuthorization() as? Authorization.Granted ?: error("Google consent did not grant access")

    suspend fun finishConnection(context: Context, grant: Authorization.Granted) {
        val account = grant.account ?: withContext(Dispatchers.IO) {
            val request = Request.Builder().url("https://www.googleapis.com/oauth2/v2/userinfo")
                .header("Authorization", "Bearer ${grant.token}")
                .cacheControl(CacheControl.Builder().noStore().build())
                .build()
            Http.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw ApiFailure(response.code)
                val body = response.body?.string() ?: throw IOException("Empty Google account response")
                JSONObject(body).optString("email").takeIf(String::isNotBlank)
                    ?: throw IOException("Google did not return an account email")
            }
        }
        rememberAccount(context, account)
    }

    suspend fun clearToken(context: Context, token: String) = DriveAuth.clearToken(context, token)

    suspend fun disconnect(context: Context, account: String) {
        val request = RevokeAccessRequest.builder()
            .setAccount(Account(account, ACCOUNT_TYPE))
            .setScopes(scopes + emailScope)
            .build()
        Identity.getAuthorizationClient(context).revokeAccess(request).await()
        synchronized(this) {
            val preferences = prefs(context)
            if (preferences.getString(ACCOUNT, null) == account) {
                preferences.edit().remove(ACCOUNT)
                    .remove(CHANNEL_ID).remove(CHANNEL_TITLE).remove(CHANNEL_IMAGE)
                    .apply()
            }
        }
    }

    suspend fun channels(token: String): List<Channel> = pages(token, "channels", "mine", "true") { item ->
        val snippet = item.optJSONObject("snippet")
        val id = item.text("id") ?: return@pages null
        val title = snippet?.text("title") ?: return@pages null
        Channel(id, title, snippet.thumbnail())
    }

    suspend fun playlists(token: String): List<Playlist> =
        pages(token, "playlists", "mine", "true", part = "snippet,contentDetails", readItem = ::playlist)

    suspend fun tracks(
        token: String,
        playlistId: String,
        expectedCount: Int? = null,
        loadedTracks: List<Track>,
        pageToken: String?,
        onPageLoaded: suspend (List<Track>, String) -> Unit,
    ): List<Track> {
        val entries = pages(
            token, "playlistItems", "playlistId", playlistId,
            part = "snippet,contentDetails",
            initialItems = loadedTracks,
            initialPageToken = pageToken,
            onPageLoaded = onPageLoaded,
            readItem = ::track,
        )
        if (entries.isNotEmpty()) return entries
        val count = expectedCount ?: pages(
            token, "playlists", "id", playlistId, part = "snippet,contentDetails", readItem = ::playlist,
        ).firstOrNull()?.itemCount
        if (count == null || count > 0) throw PlaylistEntriesUnavailable()
        return entries
    }

    /** Fetches the next playable page for the active queue, skipping unavailable rows. */
    suspend fun playbackPage(token: String, playlistId: String, pageToken: String): ContinuationPage =
        withContext(Dispatchers.IO) {
            val seen = mutableSetOf<String>()
            var next: String? = pageToken
            while (next != null && seen.add(next)) {
                ensureActive()
                val page = fetchPage(token, "playlistItems", "playlistId", playlistId, "snippet,contentDetails", next)
                val items = page.getJSONArray("items")
                val songs = (0 until items.length()).mapNotNull { track(items.getJSONObject(it)).toPlayableSong() }
                next = page.nextPageToken()
                if (songs.isNotEmpty()) return@withContext ContinuationPage(songs, next)
            }
            ContinuationPage(emptyList(), null)
        }

    private fun track(item: JSONObject): Track {
        val snippet = item.optJSONObject("snippet")
        return Track(
            id = item.text("id"),
            videoId = item.optJSONObject("contentDetails")?.text("videoId")
                ?: snippet?.optJSONObject("resourceId")?.text("videoId"),
            title = snippet?.text("title"),
            owner = snippet?.text("videoOwnerChannelTitle"),
            addedAt = snippet?.text("publishedAt")?.let(::epochSeconds),
            thumbnailUrl = snippet?.thumbnail(),
        )
    }

    private fun playlist(item: JSONObject): Playlist? {
        val snippet = item.optJSONObject("snippet") ?: return null
        return Playlist(
            id = item.text("id") ?: return null,
            title = snippet.text("title") ?: return null,
            thumbnailUrl = snippet.thumbnail(),
            itemCount = item.optJSONObject("contentDetails")
                ?.optInt("itemCount", -1)?.takeIf { it >= 0 },
        )
    }

    private fun epochSeconds(value: String): Long? = try {
        Instant.parse(value).epochSecond
    } catch (_: DateTimeParseException) {
        null
    }

    private fun JSONObject.text(name: String): String? =
        (opt(name) as? String)?.takeIf(String::isNotBlank)

    private fun JSONObject.thumbnail(): String? {
        val thumbnails = optJSONObject("thumbnails") ?: return null
        return sequenceOf("high", "medium", "standard", "default")
            .mapNotNull { thumbnails.optJSONObject(it)?.text("url") }
            .firstOrNull()
    }

    private suspend fun <T : Any> pages(
        accessToken: String,
        endpoint: String,
        parameter: String,
        value: String,
        part: String = "snippet",
        initialItems: List<T> = emptyList(),
        initialPageToken: String? = null,
        onPageLoaded: (suspend (List<T>, String) -> Unit)? = null,
        readItem: (JSONObject) -> T?,
    ): List<T> = withContext(Dispatchers.IO) {
        val results = initialItems.toMutableList()
        val seenPages = mutableSetOf<String>()
        initialPageToken?.let(seenPages::add)
        var next = initialPageToken
        do {
            ensureActive()
            val page = fetchPage(accessToken, endpoint, parameter, value, part, next)
            val items = page.getJSONArray("items")
            for (index in 0 until items.length()) {
                readItem(items.getJSONObject(index))?.let(results::add)
            }
            next = page.nextPageToken()
            next?.let { if (!seenPages.add(it)) throw IOException("Repeated YouTube page token") }
            ensureActive()
            if (next != null) {
                onPageLoaded?.invoke(results.toList(), next)
            }
        } while (next != null)
        results
    }

    private fun JSONObject.nextPageToken(): String? =
        optString("nextPageToken").takeIf(String::isNotBlank)

    private fun fetchPage(
        accessToken: String,
        endpoint: String,
        parameter: String,
        value: String,
        part: String,
        pageToken: String?,
    ): JSONObject {
        val url = api.newBuilder().addPathSegment(endpoint)
            .addQueryParameter("part", part)
            .addQueryParameter("maxResults", "50")
            .addQueryParameter(parameter, value)
            .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
            .build()
        val request = Request.Builder().url(url)
            .header("Authorization", "Bearer ${accessToken}")
            .cacheControl(CacheControl.Builder().noStore().build())
            .build()
        return Http.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw ApiFailure(response.code)
            JSONObject(response.body?.string() ?: throw IOException("Empty YouTube response"))
        }
    }

    @Suppress("DEPRECATION")
    private fun AuthorizationResult.toAuthorization(): Authorization {
        if (hasResolution()) {
            return Authorization.Consent(pendingIntent ?: error("Missing Google consent intent"))
        }
        check(grantedScopes.contains(scopes.single().scopeUri)) { "YouTube permission was not granted" }
        val token = accessToken?.takeIf(String::isNotBlank) ?: error("Google did not grant access")
        val account = toGoogleSignInAccount()?.email?.takeIf(String::isNotBlank)
        return Authorization.Granted(token, account)
    }
}
