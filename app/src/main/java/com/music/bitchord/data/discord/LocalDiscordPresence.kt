package com.music.bitchord.data.discord

import android.app.Activity
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.music.bitchord.BuildConfig
import com.music.bitchord.auth.EncryptedPrefs
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URI
import java.util.Locale

/** The playback service and activity call this on the main thread. */
internal object LocalDiscordPresence {
    const val DEFAULT_TRACK_BUTTON = "Open track"
    const val DEFAULT_LINK_BUTTON = "More info"
    private val videoId = Regex("[A-Za-z0-9_-]{11}")
    private val privateQuery = Regex("(^|&)(token|access_token|key|api_key|auth|signature|sig|expires|x-amz-[^=]+|x-goog-[^=]+)=", RegexOption.IGNORE_CASE)

    fun trackUrl(song: Song): String? =
        song.videoId.takeIf(videoId::matches)?.let { "https://music.youtube.com/watch?v=$it" }

    fun publicHttps(value: String?): String? {
        val uri = value?.let { runCatching { URI(it) }.getOrNull() } ?: return null
        val host = uri.host?.lowercase(Locale.ROOT) ?: return null
        if (uri.scheme != "https" || uri.userInfo != null || !host.contains('.') ||
            host.endsWith(".local") || host.endsWith(".localhost") ||
            host.last().isDigit() || privateQuery.containsMatchIn(uri.rawQuery.orEmpty())
        ) return null
        return uri.toASCIIString()
    }

    private val handler = Handler(Looper.getMainLooper())
    internal enum class LinkState { LOCAL, CONNECTING, LINKED, ERROR, RECONNECTING }

    private val linkState = MutableStateFlow(LinkState.LOCAL)
    val accountLink = linkState.asStateFlow()
    private var credentials: SharedPreferences? = null
    private const val REFRESH_KEY = "discord_oauth_refresh"
    private var initialized = false
    private var active = false
    private var pumpUntil = 0L
    private val pump = object : Runnable {
        override fun run() {
            pumpNative()
            var state = LinkState.entries[linkStateNative()]
            takeRefreshNative()?.let { refresh ->
                val saved = runCatching {
                    credentials?.edit()?.putString(REFRESH_KEY, refresh.ifEmpty { null })?.commit() == true
                }.getOrDefault(false)
                if (!saved) {
                    unlinkNative(true)
                    state = LinkState.ERROR
                    pumpUntil = SystemClock.elapsedRealtime() + 8_000
                }
            }
            if (linkState.value != LinkState.ERROR || state != LinkState.LOCAL) linkState.value = state
            if (active || state == LinkState.CONNECTING || state == LinkState.LINKED ||
                state == LinkState.RECONNECTING || SystemClock.elapsedRealtime() < pumpUntil
            ) {
                handler.postDelayed(this, 250)
            }
        }
    }

    fun attach(activity: Activity) {
        if (!BuildConfig.HAS_DISCORD_SDK) return
        try {
            Class.forName("com.discord.socialsdk.DiscordSocialSdkInit")
                .getMethod("setEngineActivity", Activity::class.java)
                .invoke(null, activity)
            System.loadLibrary("allcue_discord")
            if (!initialized) {
                initialized = true
                credentials = EncryptedPrefs.openSecure(activity, "allcue_discord_oauth")
                val saved = runCatching { credentials?.getString(REFRESH_KEY, null) }.getOrNull()
                if (!saved.isNullOrBlank()) {
                    linkState.value = LinkState.CONNECTING
                    resumeLinkNative(saved)
                    scheduleCallbacks()
                }
            }
        } catch (error: ReflectiveOperationException) {
            android.util.Log.w("AllCueDiscord", "Discord SDK could not initialize", error)
        } catch (error: LinkageError) {
            android.util.Log.w("AllCueDiscord", "Discord native library could not load", error)
        }
    }

    fun linkAccount() {
        if (!initialized || credentials == null) {
            linkState.value = LinkState.ERROR
            return
        }
        if (linkState.value == LinkState.CONNECTING || linkState.value == LinkState.LINKED) return
        AppSettings.setDiscordRpcEnabled(false)
        linkState.value = LinkState.CONNECTING
        linkNative()
        scheduleCallbacks()
    }

    fun unlinkAccount() {
        AppSettings.setDiscordRpcEnabled(false)
        if (!initialized) return
        runCatching { credentials?.edit()?.remove(REFRESH_KEY)?.apply() }
        active = false
        unlinkNative(true)
        linkState.value = LinkState.LOCAL
        pumpUntil = SystemClock.elapsedRealtime() + 8_000
        scheduleCallbacks()
    }

    fun update(
        title: String,
        artist: String,
        name: String,
        artwork: String?,
        quality: String?,
        firstButton: Pair<String, String>?,
        secondButton: Pair<String, String>?,
        start: Long,
        end: Long,
        kind: String,
        leadWithSong: Boolean,
    ) {
        if (!initialized || linkState.value != LinkState.LINKED) return
        active = true
        val fields = listOf(
            title, artist, name, artwork, quality, firstButton?.first, firstButton?.second,
            secondButton?.first, secondButton?.second,
        ).map { it.orEmpty().toByteArray() }.toTypedArray()
        publish(fields, start, end, kind, leadWithSong)
        scheduleCallbacks()
    }

    fun clear() {
        if (!active) return
        active = false
        clearNative()
        pumpUntil = SystemClock.elapsedRealtime() + 3_000
        scheduleCallbacks()
    }

    private fun scheduleCallbacks() {
        handler.removeCallbacks(pump)
        handler.post(pump)
    }

    private external fun publish(fields: Array<ByteArray>, start: Long, end: Long, kind: String, leadWithSong: Boolean)
    private external fun clearNative()
    private external fun pumpNative()
    private external fun linkNative()
    private external fun resumeLinkNative(saved: String)
    private external fun linkStateNative(): Int
    private external fun takeRefreshNative(): String?
    private external fun unlinkNative(revoke: Boolean)
}
