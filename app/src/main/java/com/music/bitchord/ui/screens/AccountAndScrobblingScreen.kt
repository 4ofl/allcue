package com.music.bitchord.ui.screens

import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.auth.clearSpotifyWebSession
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import org.jetbrains.compose.resources.painterResource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SwitchAccount
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.music.bitchord.ui.components.IosSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.music.bitchord.data.scrobbling.LastFmBackend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import android.net.Uri
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import coil3.compose.AsyncImage
import com.music.bitchord.data.YouTubeLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.discord.LocalDiscordPresence
import com.music.bitchord.data.model.Account
import com.music.bitchord.data.settings.AppSettings
import kotlin.math.roundToInt

@Composable
fun AccountAndScrobblingScreen(
    signedIn: Boolean,
    account: Account?,
    channelName: String?,
    onSignIn: () -> Unit,
    onSwitchChannel: () -> Unit,
    onSignOut: () -> Unit,
    onOpenListenBrainzLogin: () -> Unit,
    onOpenLastfmLogin: () -> Unit,
    onOpenLastfmDirectLogin: () -> Unit,
    onOpenDiscord: () -> Unit,
    onOpenSpotify: () -> Unit,
    onConnectYouTube: () -> Unit,
    youtubeAccount: String?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val youtubeScope = rememberCoroutineScope()
    var youtubeDisconnecting by remember { mutableStateOf(false) }
    var youtubeDisconnectFailed by remember { mutableStateOf(false) }
    val youtubeChannels by produceState<List<YouTubeLibrary.Channel>>(emptyList(), context, youtubeAccount) {
        value = youtubeAccount?.let { YouTubeLibrary.connectedChannel(context, it) }?.let(::listOf).orEmpty()
        if (youtubeAccount == null) return@produceState
        try {
            val auth = YouTubeLibrary.authorize(context, youtubeAccount)
            if (auth is YouTubeLibrary.Authorization.Granted) {
                val channels = YouTubeLibrary.channels(auth.token)
                if (channels.isNotEmpty()) {
                    value = channels
                    YouTubeLibrary.rememberChannel(context, youtubeAccount, channels.first())
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // The connection row remains available if channel metadata cannot load.
        }
    }
    val lastfmEnabled by AppSettings.lastfmEnabled.collectAsStateWithLifecycle()
    val lastfmUsername by AppSettings.lastfmUsername.collectAsStateWithLifecycle()
    val lastfmSessionKey by AppSettings.lastfmSessionKey.collectAsStateWithLifecycle()
    val lastfmScrobbleEnabled by AppSettings.lastfmScrobbleEnabled.collectAsStateWithLifecycle()
    val lastfmNowPlayingEnabled by AppSettings.lastfmNowPlaying.collectAsStateWithLifecycle()
    val lastfmPrimaryArtistOnly by AppSettings.lastfmPrimaryArtistOnly.collectAsStateWithLifecycle()
    val scrobbleMinDuration by AppSettings.scrobbleMinDuration.collectAsStateWithLifecycle()
    val scrobbleDelayPercent by AppSettings.scrobbleDelayPercent.collectAsStateWithLifecycle()
    val scrobbleDelaySeconds by AppSettings.scrobbleDelaySeconds.collectAsStateWithLifecycle()
    val listenBrainzEnabled by AppSettings.listenBrainzEnabled.collectAsStateWithLifecycle()
    val listenBrainzToken by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()
    val listenBrainzPrimaryArtistOnly by AppSettings.listenBrainzPrimaryArtistOnly.collectAsStateWithLifecycle()
    val discordMode by AppSettings.discordPresenceMode.collectAsStateWithLifecycle()
    val discordLink by LocalDiscordPresence.accountLink.collectAsStateWithLifecycle()
    val discordToken by AppSettings.discordToken.collectAsStateWithLifecycle()
    val discordTokenRejected by AppSettings.discordTokenRejected.collectAsStateWithLifecycle()
    val discordRpcEnabled by AppSettings.discordRpcEnabled.collectAsStateWithLifecycle()
    val spotifyConnected by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    val youtubePremiumAudio by AppSettings.youtubePremiumAudio.collectAsStateWithLifecycle()
    val lastFmConnected = lastfmSessionKey.isNotBlank()
    val canConnectLastFm = LastFmBackend.isConfigured

    val lastFmScope = rememberCoroutineScope()
    var lastFmBusy by remember { mutableStateOf(false) }
    var lastFmError by remember { mutableStateOf(false) }
    fun changeLastFm(action: suspend (String) -> Unit) {
        if (lastFmBusy || lastfmSessionKey.isBlank()) return
        val session = lastfmSessionKey
        lastFmBusy = true
        lastFmError = false
        lastFmScope.launch {
            try {
                action(session)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                lastFmError = true
            } finally {
                lastFmBusy = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(R.string.account_integrations))

        SettingsGroup(
            header = stringResource(R.string.search_source_youtube),
            footer = if (signedIn) stringResource(R.string.account_profiles_help) else null,
            topSpacing = 0.dp,
        ) {
            if (youtubeAccount == null) {
                YouTubeConnectionProfile(
                    title = stringResource(R.string.not_connected),
                    subtitle = stringResource(R.string.youtube_connect),
                    onClick = onConnectYouTube,
                )
            } else {
                if (youtubeChannels.isEmpty()) {
                    YouTubeConnectionProfile(
                        title = stringResource(R.string.connected),
                        subtitle = youtubeAccount,
                    )
                }
                youtubeChannels.forEachIndexed { index, channel ->
                    if (index > 0) RowDivider()
                    YouTubeConnectionProfile(
                        title = channel.title,
                        subtitle = stringResource(R.string.youtube_open_channel),
                        thumbnailUrl = channel.thumbnailUrl,
                        onClick = {
                            val url = Uri.Builder().scheme("https").authority("www.youtube.com")
                                .appendPath("channel").appendPath(channel.id).build()
                            try {
                                uriHandler.openUri(url.toString())
                            } catch (_: IllegalArgumentException) {
                                Toast.makeText(context, R.string.youtube_open_channel_failed, Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }
                if (youtubeDisconnectFailed) {
                    Text(
                        stringResource(R.string.youtube_disconnect_failed),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                FullWidthDivider()
                DestructiveRow(
                    label = stringResource(R.string.disconnect),
                    enabled = !youtubeDisconnecting,
                    onClick = {
                        youtubeDisconnecting = true
                        youtubeDisconnectFailed = false
                        youtubeScope.launch {
                            try {
                                YouTubeLibrary.disconnect(context, youtubeAccount)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                youtubeDisconnectFailed = true
                            } finally {
                                youtubeDisconnecting = false
                            }
                        }
                    },
                )
            }
            FullWidthDivider()
            SettingsRow(
                icon = SfIcons.AccountPlaceholder,
                title = stringResource(
                    if (signedIn) R.string.youtube_music_account else R.string.sign_in_youtube_music,
                ),
                subtitle = if (signedIn) account?.name ?: stringResource(R.string.signed_in)
                else stringResource(R.string.youtube_music_optional_premium),
                onClick = if (signedIn) onSwitchChannel else onSignIn,
            )
            if (signedIn) {
                FullWidthDivider()
                SettingsRow(
                    icon = SfIcons.SwitchAccount,
                    title = stringResource(R.string.listen_as),
                    subtitle = channelName ?: stringResource(R.string.default_youtube_profile),
                    onClick = onSwitchChannel,
                )
                // With the account because it is a claim about the account: only a
                // signed-in Premium session is offered the higher Opus rung.
                RowDivider()
                SettingsRow(
                    icon = SfIcons.AutoAwesome,
                    title = stringResource(R.string.youtube_premium_audio),
                    subtitle = stringResource(R.string.youtube_premium_audio_subtitle),
                    trailing = {
                        IosSwitch(
                            checked = youtubePremiumAudio,
                            onCheckedChange = AppSettings::setYoutubePremiumAudio,
                        )
                    },
                    onClick = { AppSettings.setYoutubePremiumAudio(!youtubePremiumAudio) },
                )
                FullWidthDivider()
                DestructiveRow(label = stringResource(R.string.sign_out), onClick = onSignOut)
            }
        }

        SettingsGroup(
            header = stringResource(R.string.spotify),
            footer = stringResource(R.string.spotify_connect_subtitle),
        ) {
            SettingsRow(
                iconPainter = painterResource(Res.drawable.spotify_logo),
                title = stringResource(R.string.spotify),
                subtitle = stringResource(
                    if (spotifyConnected.isNotBlank()) R.string.connected else R.string.tap_to_connect,
                ),
                onClick = onOpenSpotify,
            )
            if (spotifyConnected.isNotBlank()) {
                FullWidthDivider()
                DestructiveRow(
                    label = stringResource(R.string.spotify_disconnect),
                    onClick = {
                        clearSpotifyWebSession()
                        AppSettings.setSpotifySpdcToken("")
                    },
                )
            }
        }

        SettingsGroup(
            header = stringResource(R.string.rich_presence),
            footer = stringResource(R.string.rich_presence_footer),
        ) {
            SettingsRow(
                icon = ImageVector.vectorResource(R.drawable.ic_discord),
                title = "Discord",
                subtitle = when {
                    discordMode == AppSettings.DISCORD_MODE_EXPERIMENTAL -> when {
                        discordTokenRejected -> stringResource(R.string.discord_reconnect)
                        discordToken.isBlank() -> stringResource(R.string.not_connected)
                        !discordRpcEnabled -> stringResource(R.string.connected_presence_off)
                        else -> stringResource(R.string.sharing_listens)
                    }
                    !BuildConfig.HAS_DISCORD_SDK -> stringResource(R.string.discord_local_unavailable)
                    discordLink == LocalDiscordPresence.LinkState.CONNECTING -> stringResource(R.string.discord_link_connecting)
                    discordLink == LocalDiscordPresence.LinkState.RECONNECTING -> stringResource(R.string.discord_link_reconnecting)
                    discordLink == LocalDiscordPresence.LinkState.ERROR -> stringResource(R.string.discord_link_failed)
                    discordLink != LocalDiscordPresence.LinkState.LINKED -> stringResource(R.string.not_connected)
                    !discordRpcEnabled -> stringResource(R.string.connected_presence_off)
                    else -> stringResource(R.string.sharing_listens)
                },
                onClick = onOpenDiscord,
            )
        }

        if (AppSettings.scrobblingAvailable) {
            SettingsGroup(
                header = stringResource(R.string.scrobbling),
                footer = stringResource(R.string.scrobbling_footer),
            ) {
                SettingsRow(
                    icon = SfIcons.Cloud,
                    title = "ListenBrainz",
                    subtitle = if (listenBrainzEnabled && listenBrainzToken.isNotBlank()) {
                        stringResource(R.string.connected)
                    } else {
                        stringResource(R.string.enter_token_to_enable)
                    },
                    trailing = {
                        IosSwitch(
                            checked = listenBrainzEnabled,
                            onCheckedChange = { checked ->
                                if (checked && listenBrainzToken.isBlank()) {
                                    onOpenListenBrainzLogin()
                                } else {
                                    AppSettings.setListenBrainzEnabled(checked)
                                }
                            },
                        )
                    },
                    onClick = onOpenListenBrainzLogin,
                )
                if (listenBrainzEnabled && listenBrainzToken.isNotBlank()) {
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.GraphicEq,
                        title = stringResource(R.string.scrobble_primary_artist_only),
                        subtitle = stringResource(R.string.scrobble_primary_artist_only_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = listenBrainzPrimaryArtistOnly,
                                onCheckedChange = AppSettings::setListenBrainzPrimaryArtistOnly,
                            )
                        },
                        onClick = { AppSettings.setListenBrainzPrimaryArtistOnly(!listenBrainzPrimaryArtistOnly) },
                    )
                }
                RowDivider()
                if (lastFmConnected || canConnectLastFm) {
                    SettingsRow(
                        icon = SfIcons.History,
                        title = if (lastFmConnected) "Last.fm" else stringResource(R.string.lastfm_connect),
                        subtitle = if (lastFmConnected) stringResource(R.string.signed_in_as, lastfmUsername)
                        else stringResource(R.string.lastfm_browser_intro),
                        onClick = onOpenLastfmLogin.takeUnless { lastFmConnected },
                    )
                }
                if (!lastFmConnected) {
                    if (canConnectLastFm) RowDivider()
                    SettingsRow(
                        icon = SfIcons.Key,
                        title = stringResource(R.string.lastfm_direct_connect),
                        subtitle = stringResource(R.string.lastfm_direct_connect_subtitle),
                        onClick = onOpenLastfmDirectLogin,
                    )
                    if (!canConnectLastFm) {
                        Text(
                            stringResource(R.string.lastfm_backend_unconfigured),
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
                if (lastFmError) {
                    Text(
                        stringResource(R.string.lastfm_action_failed),
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (lastfmSessionKey.isNotBlank()) {
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.GraphicEq,
                        title = stringResource(R.string.lastfm_pause_scrobbling),
                        enabled = !lastFmBusy,
                        trailing = {
                            IosSwitch(
                                checked = !lastfmEnabled || !lastfmScrobbleEnabled,
                                onCheckedChange = { paused ->
                                    changeLastFm { LastFmBackend.pause(it, paused) }
                                },
                            )
                        },
                        onClick = { changeLastFm { LastFmBackend.pause(it, lastfmEnabled && lastfmScrobbleEnabled) } },
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.History,
                        title = stringResource(R.string.lastfm_disconnect),
                        enabled = !lastFmBusy,
                        onClick = { changeLastFm(LastFmBackend::disconnect) },
                    )
                }
                if (lastfmEnabled && lastfmSessionKey.isNotBlank()) {
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.GraphicEq,
                        title = stringResource(R.string.scrobble_primary_artist_only),
                        subtitle = stringResource(R.string.scrobble_primary_artist_only_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = lastfmPrimaryArtistOnly,
                                onCheckedChange = AppSettings::setLastfmPrimaryArtistOnly,
                            )
                        },
                        onClick = { AppSettings.setLastfmPrimaryArtistOnly(!lastfmPrimaryArtistOnly) },
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.GraphicEq,
                        title = stringResource(R.string.now_playing),
                        subtitle = stringResource(R.string.lastfm_now_playing_subtitle),
                        trailing = {
                            IosSwitch(
                                checked = lastfmNowPlayingEnabled,
                                onCheckedChange = AppSettings::setLastfmNowPlaying,
                            )
                        },
                        onClick = { AppSettings.setLastfmNowPlaying(!lastfmNowPlayingEnabled) },
                    )
                }
            }

            if (lastfmEnabled && lastfmSessionKey.isNotBlank()) {
                SettingsGroup(header = stringResource(R.string.scrobble_timing)) {
                    SliderRow(
                        icon = SfIcons.Tune,
                        title = stringResource(R.string.min_song_duration),
                        subtitle = stringResource(R.string.min_song_duration_subtitle),
                        value = "${scrobbleMinDuration}s",
                        sliderValue = scrobbleMinDuration.toFloat(),
                        onSliderValue = { AppSettings.setScrobbleMinDuration(it.roundToInt()) },
                        valueRange = 15f..120f,
                        steps = 20,
                    )
                    RowDivider()
                    SliderRow(
                        icon = SfIcons.Tune,
                        title = stringResource(R.string.scrobble_delay),
                        subtitle = stringResource(R.string.scrobble_delay_subtitle),
                        value = "${(scrobbleDelayPercent * 100).roundToInt()}%",
                        sliderValue = scrobbleDelayPercent,
                        onSliderValue = { AppSettings.setScrobbleDelayPercent(it) },
                        valueRange = 0.1f..1.0f,
                        steps = 8,
                    )
                    RowDivider()
                    SliderRow(
                        icon = SfIcons.Tune,
                        title = stringResource(R.string.max_delay),
                        subtitle = stringResource(R.string.max_delay_subtitle),
                        value = "${scrobbleDelaySeconds}s",
                        sliderValue = scrobbleDelaySeconds.toFloat(),
                        onSliderValue = { AppSettings.setScrobbleDelaySeconds(it.roundToInt()) },
                        valueRange = 30f..300f,
                        steps = 26,
                    )
                }
            }
        } else {
            // Left in place rather than dropped: a section that simply vanishes
            // reads as a feature that never existed, and this one is coming back.
            // The rows are dimmed and inert via `enabled = false`.
            SettingsGroup(
                header = stringResource(R.string.scrobbling),
                footer = stringResource(R.string.scrobbling_paused_footer),
            ) {
                SettingsRow(
                    icon = SfIcons.Cloud,
                    title = "ListenBrainz",
                    subtitle = stringResource(R.string.back_in_future_version),
                    enabled = false,
                )
                RowDivider()
                SettingsRow(
                    icon = SfIcons.History,
                    title = "Last.fm",
                    subtitle = stringResource(R.string.back_in_future_version),
                    enabled = false,
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

/** A hairline across the whole card, for setting a destructive row apart from the rows above it. */
@Composable
private fun FullWidthDivider() {
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
}

@Composable
private fun YouTubeConnectionProfile(
    title: String,
    subtitle: String? = null,
    thumbnailUrl: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(52.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline),
            contentAlignment = Alignment.Center,
        ) {
            if (thumbnailUrl.isNullOrBlank()) {
                Icon(
                    SfIcons.Person,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onClick != null) Chevron()
    }
}
