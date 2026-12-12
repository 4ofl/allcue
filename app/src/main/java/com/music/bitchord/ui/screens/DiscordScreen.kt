package com.music.bitchord.ui.screens

import com.music.bitchord.ui.icons.SfIcons
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import com.music.bitchord.ui.components.IosSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.BuildConfig
import com.music.bitchord.data.discord.LocalDiscordPresence
import com.music.bitchord.R
import com.music.bitchord.auth.clearDiscordWebSession
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.discord.DiscordRPC
import com.music.bitchord.data.discord.SuperProperties
import com.music.bitchord.data.discord.discordAudioQualityLine
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.ChoiceAlert
import com.music.bitchord.ui.components.ConfirmationAlert
import com.music.bitchord.ui.components.DiscordTokenAlert
import com.music.bitchord.ui.components.TextValueAlert
import com.music.bitchord.ui.components.thumbnailBorder
import com.my.kizzy.rpc.KizzyRPC
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Which dot Discord draws on the avatar, and what it tells other people. */
enum class DiscordPresenceStatus(val value: String, val label: String, val detail: String) {
    AUTO("auto", "Match Discord", "Try to share while another Discord client is visible"),
    ONLINE("online", "Online", "Green dot"),
    IDLE("idle", "Idle", "Amber crescent — as if away"),
    DND("dnd", "Do not disturb", "Red dash — suppresses their notifications too"),
}

/**
 * The verb on the profile. All four render the same card; only the line above it
 * changes, so this is purely how you'd rather have it read.
 */
enum class DiscordActivityKind(val value: String, val verb: String, val label: String) {
    LISTENING("listening", "Listening to", "Listening"),
    PLAYING("playing", "Playing", "Playing"),
    WATCHING("watching", "Watching", "Watching"),
    COMPETING("competing", "Competing in", "Competing"),
}

/**
 * The dialogs the Discord screen opens. Hoisted out to an enum because they are
 * rendered by the activity, above the tab bar and mini player, rather than
 * inside the scrolling screen where a full-screen scrim would be trapped.
 */
enum class DiscordDialog {
    TOKEN,
    STATUS,
    ACTIVITY_TYPE,
    ACTIVITY_NAME,
    BUTTON_1,
    BUTTON_2,
    BUTTON_2_URL,
    EXPERIMENTAL_DISCLAIMER,
}

private fun statusOf(value: String) =
    DiscordPresenceStatus.entries.firstOrNull { it.value == value } ?: DiscordPresenceStatus.AUTO

private fun kindOf(value: String) =
    DiscordActivityKind.entries.firstOrNull { it.value == value } ?: DiscordActivityKind.LISTENING

@Composable
private fun localizedStatusCopy(): Map<DiscordPresenceStatus, Pair<String, String>> = mapOf(
    DiscordPresenceStatus.AUTO to (
        stringResource(R.string.status_auto) to stringResource(R.string.status_auto_detail)
        ),
    DiscordPresenceStatus.ONLINE to (
        stringResource(R.string.status_online) to stringResource(R.string.status_online_detail)
        ),
    DiscordPresenceStatus.IDLE to (
        stringResource(R.string.status_idle) to stringResource(R.string.status_idle_detail)
        ),
    DiscordPresenceStatus.DND to (
        stringResource(R.string.status_dnd) to stringResource(R.string.status_dnd_detail)
        ),
)

@Composable
private fun localizedActivityCopy(): Map<DiscordActivityKind, Pair<String, String>> = mapOf(
    DiscordActivityKind.LISTENING to (
        stringResource(R.string.activity_listening) to stringResource(R.string.verb_listening)
        ),
    DiscordActivityKind.PLAYING to (
        stringResource(R.string.activity_playing) to stringResource(R.string.verb_playing)
        ),
    DiscordActivityKind.WATCHING to (
        stringResource(R.string.activity_watching) to stringResource(R.string.verb_watching)
        ),
    DiscordActivityKind.COMPETING to (
        stringResource(R.string.activity_competing) to stringResource(R.string.verb_competing)
        ),
)

@Composable
private fun DiscordPresenceStatus.localizedLabel(): String =
    localizedStatusCopy().getValue(this).first

@Composable
private fun DiscordActivityKind.localizedLabel(): String =
    localizedActivityCopy().getValue(this).first

@Composable
private fun DiscordActivityKind.localizedVerb(): String =
    localizedActivityCopy().getValue(this).second

/**
 * Discord Rich Presence: the account it posts as, what the card says, and a
 * live preview of it.
 *
 * The preview is the point of the screen. Every field here changes something
 * about a card the user cannot see from inside this app — so it draws the card
 * as Discord will, from the track actually playing, and updates as they type.
 */
@Composable
fun DiscordScreen(
    song: Song?,
    positionMs: Long,
    durationMs: Long,
    onOpenLogin: () -> Unit,
    onOpenDialog: (DiscordDialog) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val presenceMode by AppSettings.discordPresenceMode.collectAsStateWithLifecycle()
    val experimentalAccepted by AppSettings.discordExperimentalAccepted.collectAsStateWithLifecycle()
    val rpcEnabled by AppSettings.discordRpcEnabled.collectAsStateWithLifecycle()
    val accountLink by LocalDiscordPresence.accountLink.collectAsStateWithLifecycle()
    val token by AppSettings.discordToken.collectAsStateWithLifecycle()
    val tokenRejected by AppSettings.discordTokenRejected.collectAsStateWithLifecycle()
    val username by AppSettings.discordUsername.collectAsStateWithLifecycle()
    val name by AppSettings.discordName.collectAsStateWithLifecycle()
    val avatar by AppSettings.discordAvatar.collectAsStateWithLifecycle()
    val useDetails by AppSettings.discordUseDetails.collectAsStateWithLifecycle()
    val showAudioQuality by AppSettings.discordShowAudioQuality.collectAsStateWithLifecycle()
    val advancedMode by AppSettings.discordAdvancedMode.collectAsStateWithLifecycle()
    val status by AppSettings.discordStatus.collectAsStateWithLifecycle()
    val activityType by AppSettings.discordActivityType.collectAsStateWithLifecycle()
    val activityName by AppSettings.discordActivityName.collectAsStateWithLifecycle()
    val button1Text by AppSettings.discordButton1Text.collectAsStateWithLifecycle()
    val button1Visible by AppSettings.discordButton1Visible.collectAsStateWithLifecycle()
    val button2Text by AppSettings.discordButton2Text.collectAsStateWithLifecycle()
    val button2Visible by AppSettings.discordButton2Visible.collectAsStateWithLifecycle()
    val button2Url by AppSettings.discordLocalButtonUrl.collectAsStateWithLifecycle()
    val infoDismissed by AppSettings.discordInfoDismissed.collectAsStateWithLifecycle()
    val nerdStats by NerdStats.current.collectAsStateWithLifecycle()

    val isExperimental = presenceMode == AppSettings.DISCORD_MODE_EXPERIMENTAL
    val officialSdkAvailable = BuildConfig.HAS_DISCORD_SDK
    val tokenConnected = token.isNotEmpty() && !tokenRejected
    val canShare = if (isExperimental) {
        tokenConnected
    } else {
        officialSdkAvailable && accountLink == LocalDiscordPresence.LinkState.LINKED
    }
    val sharing = canShare && rpcEnabled
    val setSharing: (Boolean) -> Unit = { enabled ->
        if (isExperimental) {
            if (tokenConnected) AppSettings.setDiscordRpcEnabled(enabled)
        } else if (LocalDiscordPresence.accountLink.value == LocalDiscordPresence.LinkState.LINKED) {
            AppSettings.setDiscordRpcEnabled(enabled)
        }
    }
    val discordIcon = ImageVector.vectorResource(R.drawable.ic_discord)

    LaunchedEffect(isExperimental, token, tokenRejected) {
        if (!isExperimental || tokenRejected) return@LaunchedEffect
        if (token.isEmpty()) {
            AppSettings.setDiscordAccount("", "", null)
            return@LaunchedEffect
        }
        val info = withContext(Dispatchers.IO) {
            KizzyRPC.getUserInfo(token, SuperProperties.userAgent, SuperProperties.superPropertiesBase64)
        }
        if (AppSettings.discordToken.value != token) return@LaunchedEffect
        info.onSuccess {
            AppSettings.setDiscordAccount(it.username, it.name, it.avatar)
        }.onFailure {
            if (it is KizzyRPC.RejectedTokenException) AppSettings.markDiscordTokenRejected(token)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(R.string.discord))

        SettingsGroup(
            header = stringResource(R.string.discord_mode_header),
            footer = stringResource(R.string.discord_mode_footer),
        ) {
            SettingsRow(
                icon = discordIcon,
                title = stringResource(R.string.discord_mode_official),
                subtitle = stringResource(R.string.discord_mode_official_detail),
                trailing = {
                    if (!isExperimental) {
                        Icon(
                            imageVector = SfIcons.Check,
                            contentDescription = stringResource(R.string.selected),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                },
                onClick = { AppSettings.setDiscordPresenceMode(AppSettings.DISCORD_MODE_OFFICIAL) },
            )
            RowDivider()
            SettingsRow(
                icon = SfIcons.Warning,
                title = stringResource(R.string.discord_mode_experimental),
                subtitle = stringResource(R.string.discord_mode_experimental_detail),
                trailing = {
                    if (isExperimental) {
                        Icon(
                            imageVector = SfIcons.Check,
                            contentDescription = stringResource(R.string.selected),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                },
                onClick = {
                    if (experimentalAccepted) {
                        AppSettings.setDiscordPresenceMode(AppSettings.DISCORD_MODE_EXPERIMENTAL)
                    } else {
                        onOpenDialog(DiscordDialog.EXPERIMENTAL_DISCLAIMER)
                    }
                },
            )
        }

        if (isExperimental) {
            Spacer(Modifier.height(26.dp))
            DiscordAccountCard(
                connected = tokenConnected,
                reconnect = tokenRejected,
                name = name,
                username = username,
                avatar = avatar,
                status = statusOf(status),
                icon = discordIcon,
                onConnect = onOpenLogin,
            )

            if (!tokenConnected) {
                SettingsGroup(
                    footer = stringResource(R.string.discord_experimental_sign_in_footer),
                ) {
                    SettingsRow(
                        icon = SfIcons.Key,
                        title = stringResource(R.string.enter_token_instead),
                        subtitle = stringResource(R.string.enter_token_instead_subtitle),
                        onClick = { onOpenDialog(DiscordDialog.TOKEN) },
                    )
                }
            }

            AnimatedVisibility(visible = !infoDismissed) {
                NoticeCard(
                    text = stringResource(R.string.discord_token_warning),
                    onDismiss = { AppSettings.setDiscordInfoDismissed(true) },
                )
            }
        }

        SettingsGroup(
            header = stringResource(R.string.rich_presence),
            footer = when {
                isExperimental -> stringResource(R.string.discord_presence_footer)
                officialSdkAvailable -> stringResource(R.string.discord_local_hint)
                else -> stringResource(R.string.discord_local_unavailable)
            },
        ) {
            if (!isExperimental && officialSdkAvailable) {
                val canLink = accountLink == LocalDiscordPresence.LinkState.LOCAL ||
                    accountLink == LocalDiscordPresence.LinkState.ERROR
                SettingsRow(
                    icon = discordIcon,
                    title = stringResource(
                        when (accountLink) {
                            LocalDiscordPresence.LinkState.LOCAL, LocalDiscordPresence.LinkState.ERROR ->
                                R.string.discord_link_account
                            LocalDiscordPresence.LinkState.CONNECTING -> R.string.discord_link_connecting
                            LocalDiscordPresence.LinkState.LINKED -> R.string.discord_link_connected
                            LocalDiscordPresence.LinkState.RECONNECTING -> R.string.discord_link_reconnecting
                        },
                    ),
                    subtitle = if (accountLink == LocalDiscordPresence.LinkState.ERROR) {
                        stringResource(R.string.discord_link_failed)
                    } else null,
                    onClick = if (canLink) LocalDiscordPresence::linkAccount else null,
                )
                if (accountLink != LocalDiscordPresence.LinkState.LOCAL) {
                    RowDivider()
                    SettingsRow(
                        title = stringResource(R.string.discord_use_local),
                        onClick = LocalDiscordPresence::unlinkAccount,
                    )
                }
                RowDivider()
            }
            SettingsRow(
                icon = discordIcon,
                title = stringResource(R.string.show_what_playing),
                subtitle = if (isExperimental && !tokenConnected) {
                    stringResource(R.string.connect_account_first)
                } else null,
                enabled = canShare,
                trailing = {
                    IosSwitch(
                        checked = sharing,
                        onCheckedChange = setSharing,
                        enabled = canShare,
                    )
                },
                onClick = { setSharing(!sharing) },
            )
            RowDivider()
            SettingsRow(
                icon = SfIcons.Label,
                title = stringResource(R.string.lead_with_song),
                subtitle = stringResource(R.string.lead_with_song_subtitle),
                enabled = sharing,
                trailing = {
                    IosSwitch(
                        checked = useDetails,
                        onCheckedChange = AppSettings::setDiscordUseDetails,
                        enabled = sharing,
                    )
                },
                onClick = { AppSettings.setDiscordUseDetails(!useDetails) },
            )
            RowDivider()
            SettingsRow(
                icon = SfIcons.GraphicEq,
                title = stringResource(R.string.discord_show_audio_quality),
                subtitle = stringResource(R.string.discord_show_audio_quality_subtitle),
                enabled = sharing,
                trailing = {
                    IosSwitch(
                        checked = showAudioQuality,
                        onCheckedChange = AppSettings::setDiscordShowAudioQuality,
                        enabled = sharing,
                    )
                },
                onClick = { AppSettings.setDiscordShowAudioQuality(!showAudioQuality) },
            )
            RowDivider()
            SettingsRow(
                icon = SfIcons.Tune,
                title = stringResource(R.string.customize_card),
                subtitle = stringResource(R.string.customize_card_subtitle),
                enabled = sharing,
                trailing = {
                    IosSwitch(
                        checked = advancedMode,
                        onCheckedChange = AppSettings::setDiscordAdvancedMode,
                        enabled = sharing,
                    )
                },
                onClick = { AppSettings.setDiscordAdvancedMode(!advancedMode) },
            )
        }

        AnimatedVisibility(visible = sharing && advancedMode) {
            Column(Modifier.fillMaxWidth()) {
                SettingsGroup(header = stringResource(R.string.presence)) {
                    if (isExperimental) {
                        SettingsRow(
                            icon = SfIcons.RadioButtonChecked,
                            title = stringResource(R.string.status),
                            value = statusOf(status).localizedLabel(),
                            onClick = { onOpenDialog(DiscordDialog.STATUS) },
                        )
                        RowDivider()
                    }
                    SettingsRow(
                        icon = SfIcons.Tune,
                        title = stringResource(R.string.activity),
                        value = kindOf(activityType).localizedLabel(),
                        onClick = { onOpenDialog(DiscordDialog.ACTIVITY_TYPE) },
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.Label,
                        title = stringResource(R.string.name),
                        subtitle = activityName.ifEmpty { appName() },
                        onClick = { onOpenDialog(DiscordDialog.ACTIVITY_NAME) },
                    )
                }

                SettingsGroup(
                    header = stringResource(R.string.buttons),
                    footer = stringResource(R.string.discord_buttons_footer),
                ) {
                    SettingsRow(
                        icon = SfIcons.SmartButton,
                        title = stringResource(R.string.first_button),
                        subtitle = button1Text.ifEmpty {
                            if (isExperimental) DiscordRPC.DEFAULT_BUTTON_1 else LocalDiscordPresence.DEFAULT_TRACK_BUTTON
                        },
                        trailing = {
                            IosSwitch(
                                checked = button1Visible,
                                onCheckedChange = AppSettings::setDiscordButton1Visible,
                            )
                        },
                        onClick = { onOpenDialog(DiscordDialog.BUTTON_1) },
                    )
                    RowDivider()
                    SettingsRow(
                        icon = SfIcons.SmartButton,
                        title = stringResource(R.string.second_button),
                        subtitle = button2Text.ifEmpty {
                            if (isExperimental) DiscordRPC.DEFAULT_BUTTON_2 else LocalDiscordPresence.DEFAULT_LINK_BUTTON
                        },
                        trailing = {
                            IosSwitch(
                                checked = button2Visible,
                                onCheckedChange = AppSettings::setDiscordButton2Visible,
                            )
                        },
                        onClick = { onOpenDialog(DiscordDialog.BUTTON_2) },
                    )
                    if (!isExperimental) {
                        RowDivider()
                        SettingsRow(
                            icon = SfIcons.SmartButton,
                            title = "Second button link",
                            subtitle = button2Url.ifBlank { "Add an HTTPS link" },
                            onClick = { onOpenDialog(DiscordDialog.BUTTON_2_URL) },
                        )
                    }
                }
            }
        }

        SettingsGroup(
            header = stringResource(R.string.preview),
            footer = if (song == null) stringResource(R.string.play_to_preview) else null,
        ) {
            RichPresencePreview(
                song = song,
                positionMs = positionMs,
                durationMs = durationMs,
                heading = activityName.ifEmpty { appName() },
                verb = kindOf(activityType).localizedVerb(),
                useDetails = useDetails,
                audioQuality = discordAudioQualityLine(nerdStats).takeIf { showAudioQuality },
                button1Text = button1Text,
                button1Visible = button1Visible,
                button2Text = button2Text,
                button2Visible = button2Visible,
                button2Url = button2Url,
                isExperimental = isExperimental,
            )
        }

        if (isExperimental && token.isNotBlank()) {
            SettingsGroup {
                DestructiveRow(
                    label = stringResource(R.string.disconnect),
                    onClick = {
                        AppSettings.clearDiscordAccount()
                        clearDiscordWebSession()
                    },
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

/** Who this posts as. Same frame as [AccountCard], with Discord's status dot. */
@Composable
private fun DiscordAccountCard(
    connected: Boolean,
    reconnect: Boolean,
    name: String,
    username: String,
    avatar: String,
    status: DiscordPresenceStatus,
    icon: ImageVector,
    onConnect: () -> Unit,
) {
    val cardColor = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GROUP_INSET)
            .clip(GroupShape)
            .background(cardColor)
            .then(if (connected) Modifier else Modifier.clickable(onClick = onConnect))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp)) {
            if (avatar.isNotEmpty()) {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(52.dp).clip(CircleShape).thumbnailBorder(CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outline),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            if (connected) {
                Box(
                    modifier = Modifier
                        .size(15.dp)
                        .align(Alignment.BottomEnd)
                        // Discord rings the dot in the card's own colour so it
                        // reads as punched out of the avatar rather than on it.
                        .border(2.5.dp, cardColor, CircleShape)
                        .padding(2.5.dp)
                        .clip(CircleShape)
                        .background(
                            when (status) {
                                DiscordPresenceStatus.IDLE -> MaterialTheme.colorScheme.tertiary
                                DiscordPresenceStatus.DND -> MaterialTheme.colorScheme.error
                                DiscordPresenceStatus.AUTO, DiscordPresenceStatus.ONLINE -> MaterialTheme.colorScheme.primary
                            },
                        ),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = when {
                    reconnect -> stringResource(R.string.discord_reconnect)
                    connected -> name.ifEmpty { stringResource(R.string.connected) }
                    else -> stringResource(R.string.not_connected)
                },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = when {
                    reconnect -> stringResource(R.string.discord_reconnect_detail)
                    username.isNotEmpty() -> "@$username"
                    connected -> stringResource(R.string.discord_account)
                    else -> stringResource(R.string.tap_to_sign_in_discord)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (!connected) {
            Spacer(Modifier.width(8.dp))
            Chevron()
        }
    }
}

/** A one-off explanation with its own dismiss, shaped like a settings group. */
@Composable
private fun NoticeCard(text: String, onDismiss: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Same 26dp gap SettingsGroup leaves above itself, so this sits in
            // the rhythm of the groups either side of it.
            .padding(start = GROUP_INSET, end = GROUP_INSET, top = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(GroupShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(R.string.got_it),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun RichPresencePreview(
    song: Song?,
    positionMs: Long,
    durationMs: Long,
    heading: String,
    verb: String,
    useDetails: Boolean,
    audioQuality: String?,
    button1Text: String,
    button1Visible: Boolean,
    button2Text: String,
    button2Visible: Boolean,
    button2Url: String,
    isExperimental: Boolean,
) {
    val context = LocalContext.current
    val title = song?.title ?: stringResource(R.string.widget_preview_title)
    val artist = song?.artist ?: stringResource(R.string.widget_preview_artist)

    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            text = "$verb $heading".uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.W700,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(12.dp))

        Row(verticalAlignment = Alignment.Top) {
            val artShape = RoundedCornerShape(6.dp)
            if (song?.thumbnailUrl != null) {
                AsyncImage(
                    model = song.artworkAt(CARD_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(84.dp).clip(artShape).thumbnailBorder(artShape),
                )
            } else {
                Box(
                    Modifier
                        .size(84.dp)
                        .clip(artShape)
                        .background(MaterialTheme.colorScheme.outline),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // Discord bolds whichever line `status_display_type` names, and
                // that is the one it also repeats next to the user's name in a
                // member list — so which of these is emphasised is the whole
                // point of the "Lead with the song" switch.
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    fontWeight = if (useDetails) FontWeight.W700 else FontWeight.W400,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    fontWeight = if (useDetails) FontWeight.W400 else FontWeight.W700,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                audioQuality?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(8.dp))
                ProgressLine(positionMs = positionMs, durationMs = durationMs)
            }
        }

        val resolved = { text: String, fallback: String ->
            val chosen = text.ifEmpty { fallback }
            if (song != null) DiscordRPC.resolveVariables(chosen, song) else chosen
        }
        val trackUrl = if (isExperimental) {
            song?.let(DiscordRPC::watchUrl)
        } else {
            song?.let(LocalDiscordPresence::trackUrl)
        }
        if (button1Visible && (isExperimental || trackUrl != null || song == null)) {
            Spacer(Modifier.height(12.dp))
            PresenceButton(
                label = resolved(
                    button1Text,
                    if (isExperimental) DiscordRPC.DEFAULT_BUTTON_1 else LocalDiscordPresence.DEFAULT_TRACK_BUTTON,
                ),
                enabled = trackUrl != null,
                onClick = {
                    trackUrl?.let {
                        context.startActivity(
                            Intent(Intent.ACTION_VIEW, it.toUri()),
                        )
                    }
                },
            )
        }
        val secondUrl = if (isExperimental) DiscordRPC.PROJECT_URL else LocalDiscordPresence.publicHttps(button2Url)
        if (button2Visible && secondUrl != null) {
            Spacer(Modifier.height(8.dp))
            PresenceButton(
                label = resolved(
                    button2Text,
                    if (isExperimental) DiscordRPC.DEFAULT_BUTTON_2 else LocalDiscordPresence.DEFAULT_LINK_BUTTON,
                ),
                enabled = true,
                onClick = {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, secondUrl.toUri()),
                    )
                },
            )
        }
    }
}

/** Discord's flat, full-width secondary button. */
@Composable
private fun PresenceButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 0.9f else 0.4f))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = if (enabled) 1f else 0.5f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Elapsed and total, either side of a plain track.
 *
 * Deliberately plain: Discord's own bar is a flat 4px rule, and the wavy
 * indicator this is otherwise shaped like would be this app's idiom leaking
 * into a picture of somewhere else.
 */
@Composable
private fun ProgressLine(positionMs: Long, durationMs: Long) {
    val fraction = if (durationMs > 0) {
        (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    } else {
        0f
    }
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outline),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatClock(positionMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = formatClock(durationMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatClock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(Locale.ROOT, total / 60, total % 60)
}

/**
 * The Discord screen's dialogs, rendered by the activity so their scrim covers
 * the tab bar and mini player like every other alert in the app.
 */
@Composable
fun DiscordDialogHost(
    which: DiscordDialog,
    hazeState: HazeState,
    onDismiss: () -> Unit,
) {
    val rejectedToken = stringResource(R.string.discord_token_rejected)
    val isExperimental = AppSettings.discordPresenceMode.collectAsStateWithLifecycle().value ==
        AppSettings.DISCORD_MODE_EXPERIMENTAL
    when (which) {
        DiscordDialog.EXPERIMENTAL_DISCLAIMER -> {
            ConfirmationAlert(
                hazeState = hazeState,
                title = stringResource(R.string.discord_experimental_disclaimer_title),
                description = stringResource(R.string.discord_experimental_disclaimer_body),
                confirmLabel = stringResource(R.string.discord_experimental_accept),
                onConfirm = {
                    AppSettings.setDiscordExperimentalAccepted(true)
                    AppSettings.setDiscordPresenceMode(AppSettings.DISCORD_MODE_EXPERIMENTAL)
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        DiscordDialog.TOKEN -> {
            val scope = rememberCoroutineScope()
            var input by remember { mutableStateOf("") }
            var error by remember { mutableStateOf<String?>(null) }
            var checking by remember { mutableStateOf(false) }
            DiscordTokenAlert(
                hazeState = hazeState,
                tokenInput = input,
                onTokenInputChange = { input = it },
                error = error,
                loading = checking,
                onSave = {
                    checking = true
                    error = null
                    scope.launch {
                        val trimmed = input.trim()
                        val info = withContext(Dispatchers.IO) {
                            KizzyRPC.getUserInfo(
                                trimmed,
                                SuperProperties.userAgent,
                                SuperProperties.superPropertiesBase64,
                            )
                        }
                        info.onSuccess {
                            AppSettings.setDiscordAccount(it.username, it.name, it.avatar)
                            AppSettings.setDiscordToken(trimmed)
                            onDismiss()
                        }.onFailure {
                            error = rejectedToken
                            checking = false
                        }
                    }
                },
                onDismiss = onDismiss,
            )
        }

        DiscordDialog.STATUS -> {
            val current by AppSettings.discordStatus.collectAsStateWithLifecycle()
            val copy = localizedStatusCopy()
            ChoiceAlert(
                hazeState = hazeState,
                title = stringResource(R.string.status),
                message = stringResource(R.string.status_dialog_message),
                options = DiscordPresenceStatus.entries,
                selected = statusOf(current),
                confirmSelection = true,
                label = { copy.getValue(it).first },
                detail = { copy.getValue(it).second },
                onSelect = {
                    AppSettings.setDiscordStatus(it.value)
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        DiscordDialog.ACTIVITY_TYPE -> {
            val current by AppSettings.discordActivityType.collectAsStateWithLifecycle()
            // Read out here: `detail` is a plain lambda, so the composable
            // lookup can't happen inside it.
            val name = AppSettings.discordActivityName.value.ifEmpty { appName() }
            val copy = localizedActivityCopy()
            ChoiceAlert(
                hazeState = hazeState,
                title = stringResource(R.string.activity),
                message = stringResource(R.string.activity_dialog_message),
                options = DiscordActivityKind.entries,
                selected = kindOf(current),
                label = { copy.getValue(it).first },
                detail = { "\"${copy.getValue(it).second} $name\"" },
                onSelect = {
                    AppSettings.setDiscordActivityType(it.value)
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        DiscordDialog.ACTIVITY_NAME -> {
            val current by AppSettings.discordActivityName.collectAsStateWithLifecycle()
            var input by remember { mutableStateOf(current) }
            TextValueAlert(
                hazeState = hazeState,
                title = stringResource(R.string.name),
                message = stringResource(R.string.activity_name_message, appName()),
                placeholder = appName(),
                value = input,
                onValueChange = { input = it },
                onSave = {
                    AppSettings.setDiscordActivityName(input.trim())
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        DiscordDialog.BUTTON_2_URL -> {
            val current by AppSettings.discordLocalButtonUrl.collectAsStateWithLifecycle()
            var input by remember { mutableStateOf(current) }
            TextValueAlert(
                hazeState = hazeState,
                title = "Second button link",
                message = "Enter a public HTTPS link, or leave it blank to hide the button.",
                placeholder = "https://",
                value = input,
                onValueChange = { input = it },
                onSave = {
                    AppSettings.setDiscordLocalButtonUrl(LocalDiscordPresence.publicHttps(input.trim()).orEmpty())
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }

        DiscordDialog.BUTTON_1, DiscordDialog.BUTTON_2 -> {
            val first = which == DiscordDialog.BUTTON_1
            val flow = if (first) AppSettings.discordButton1Text else AppSettings.discordButton2Text
            val current by flow.collectAsStateWithLifecycle()
            var input by remember { mutableStateOf(current) }
            TextValueAlert(
                hazeState = hazeState,
                title = if (first) stringResource(R.string.first_button)
                else stringResource(R.string.second_button),
                message = stringResource(R.string.discord_button_variables),
                placeholder = if (first) {
                    if (isExperimental) DiscordRPC.DEFAULT_BUTTON_1 else LocalDiscordPresence.DEFAULT_TRACK_BUTTON
                } else {
                    if (isExperimental) DiscordRPC.DEFAULT_BUTTON_2 else LocalDiscordPresence.DEFAULT_LINK_BUTTON
                },
                value = input,
                onValueChange = { input = it },
                onSave = {
                    if (first) {
                        AppSettings.setDiscordButton1Text(input.trim())
                    } else {
                        AppSettings.setDiscordButton2Text(input.trim())
                    }
                    onDismiss()
                },
                onDismiss = onDismiss,
            )
        }
    }
}

/** The app's own label, minus the dev flavor's suffix. Matches [DiscordRPC]. */
@Composable
private fun appName(): String =
    "AllCue"
