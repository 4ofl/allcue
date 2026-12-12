package com.music.bitchord

import com.music.bitchord.ui.components.SUPPORTED_LANGUAGES
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Check locale coverage for base strings. AllCue strings awaiting translation may use
 * the Android English fallback only when listed explicitly below.
 */
@RunWith(Parameterized::class)
class LocaleStringsTest(private val tag: String) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun locales(): List<String> = SUPPORTED_LANGUAGES.map { it.tag }.filter { it != "en" }

        private val resDir: File by lazy {
            val projectRoot = File(".").canonicalFile
            if (File(projectRoot, "app/src/main/res").exists()) {
                File(projectRoot, "app/src/main/res")
            } else {
                File(projectRoot, "src/main/res")
            }
        }

        private fun parse(file: File): Document =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)

        /** Keys that need translating: `translatable="false"` entries are excluded. */
        private fun translatableKeys(doc: Document): Set<String> {
            val keys = mutableSetOf<String>()
            for (tagName in listOf("string", "plurals", "string-array")) {
                val nodes = doc.getElementsByTagName(tagName)
                for (i in 0 until nodes.length) {
                    val element = nodes.item(i) as Element
                    if (element.getAttribute("translatable") == "false") continue
                    val name = element.getAttribute("name")
                    if (name.isNotEmpty()) keys.add(name)
                }
            }
            return keys
        }

        // AllCue 0.1 strings currently shipped with the English fallback.
        // Remove a key here when its translations are available.
        private val pendingTranslations = setOf(
            "spotify_track_no_playable_match",
            "spotify_repair_count",
            "spotify_repair_title",
            "spotify_repair_save_failed",
            "spotify_repair_searching",
            "spotify_repair_search_failed",
            "spotify_repair_no_results",
            "spotify_repair_choose",
            "discord_link_account",
            "discord_link_connected",
            "discord_link_connecting",
            "discord_link_failed",
            "discord_link_reconnecting",
            "discord_local_hint",
            "discord_local_presence",
            "discord_local_unavailable",
            "discord_use_local",
            "discord_mode_header",
            "discord_reconnect",
            "discord_reconnect_detail",
            "discord_experimental_sign_in_footer",
            "discord_mode_official",
            "discord_mode_official_detail",
            "discord_mode_experimental",
            "discord_mode_experimental_detail",
            "discord_mode_footer",
            "discord_experimental_disclaimer_title",
            "discord_experimental_disclaimer_body",
            "discord_experimental_accept",
            "status_auto",
            "status_auto_detail",
            "lastfm_direct_connect",
            "lastfm_direct_connect_subtitle",
            "lastfm_api_key_label",
            "lastfm_api_secret_label",
            "lastfm_api_credentials",
            "lastfm_api_credentials_required",
            "alert_expanded",
            "alert_collapsed",
            "spotify_import_options",
            "spotify_import_link_label",
            "webdav_file_exists",
            "smb_host_label",
            "smb_share_label",
            "addon_url_label",
            "lastfm_direct_login_description",
            "lastfm_action_failed",
            "lastfm_backend_unconfigured",
            "lastfm_browser_expired",
            "lastfm_browser_intro",
            "lastfm_browser_pending",
            "lastfm_browser_return",
            "lastfm_browser_wait",
            "lastfm_connect",
            "lastfm_disconnect",
            "lastfm_finish_connecting",
            "lastfm_open_browser",
            "lastfm_pause_scrobbling",
            "settings_about",
            "settings_app_version",
            "settings_build_number",
            "settings_developer",
            "settings_version_and_build",
            "spotify_import_background",
            "spotify_import_library_paused",
            "spotify_import_library_progress",
            "spotify_import_recovered_local",
            "unsupported_search_link",
            "onboarding_welcome",
            "onboarding_welcome_body",
            "onboarding_start_listening",
            "onboarding_import_playlist",
            "onboarding_skip",
            "continue_with_google",
            "home_discover",
            "home_not_interested",
            "home_albums_and_singles",
            "home_song_mixes",
            "home_music_videos",
            "home_more_like_you_play",
            "youtube_connect",
            "youtube_connected_status",
            "youtube_connected_channel",
            "youtube_music_signed_in_status",
            "check_for_updates",
            "update_up_to_date",
            "update_check_failed",
            "youtube_playlists_title",
            "youtube_playlist_loaded_count",
            "youtube_playlist_still_loading",
            "youtube_readonly_description",
            "youtube_music_optional_premium",
            "youtube_play_services_required",
            "youtube_connection_failed",
            "youtube_disconnect_failed",
            "youtube_load_failed",
            "youtube_access_denied",
            "youtube_reconnect",
            "youtube_rate_limited",
            "youtube_loading",
            "youtube_no_playlists",
            "youtube_empty_playlist",
            "youtube_library_connect_prompt",
            "youtube_open_channel",
            "youtube_open_channel_failed",
            "youtube_entries_unavailable",
            "listen_together_guest_intro",
            "listen_together_guest_name_required",
            "listen_together_identity_unavailable",
            "listen_together_youtube_listener",
            "youtube_track_unavailable",
        )

        private val baseKeys: Set<String> by lazy {
            translatableKeys(parse(File(resDir, "values/strings.xml")))
        }

        /**
         * App language tags are BCP-47 (`zh-CN` / `zh-TW`) while Android
         * resource directories use `-r` regions (`values-zh`, `values-zh-rTW`).
         * Mirrors what Android resolves at runtime: Simplified is the bare
         * `zh` catalogue, Traditional is `zh-rTW`.
         */
        internal fun tagToQualifier(tag: String): String = when (tag) {
            "zh-CN" -> "zh"
            "zh-TW" -> "zh-rTW"
            else -> tag
        }
    }

    @Test
    fun strings_containsAllBaseKeys() {
        val qualifier = tagToQualifier(tag)
        val localeFile = File(resDir, "values-$qualifier/strings.xml")
        assertTrue("values-$qualifier/strings.xml must exist (for language tag $tag)", localeFile.exists())

        val missingKeys = baseKeys - translatableKeys(parse(localeFile)) - pendingTranslations
        assertTrue(
            "values-$qualifier/strings.xml (language $tag) is missing ${missingKeys.size} keys from values/strings.xml: $missingKeys",
            missingKeys.isEmpty(),
        )
    }
}
