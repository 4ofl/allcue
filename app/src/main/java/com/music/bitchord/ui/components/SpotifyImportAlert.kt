package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import com.music.bitchord.ui.MainViewModel.SpotifyImportState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.spotify.SpotifyImporter
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi

private val IMPORT_LANGUAGES = listOf(
    "Tamil",
    "Telugu",
    "Kannada",
    "Malayalam",
    "Hindi",
    "English",
    "Multilingual",
    "No Preference",
    "Manual / Other",
)

/**
 * Paste a Spotify playlist link, match its songs on YouTube Music, keep the result.
 *
 * The same frosted card as the addon editor, rather than a Material dialog.
 * The "who can see it" row exists only for [signedIn]: it is a YouTube Music
 * setting, and a playlist kept on this device has no audience to choose.
 * Songs that matched nothing are listed once the playlist is made, instead of
 * being dropped without a word.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun SpotifyImportAlert(
    hazeState: HazeState,
    signedIn: Boolean,
    state: SpotifyImportState,
    initialLink: String,
    onStart: (String, String?, PlaylistPrivacy) -> Unit,
    onDismiss: () -> Unit,
    onOpenPlaylist: (String, String) -> Unit,
) {
    var link by remember(initialLink) { mutableStateOf(initialLink) }
    var optionsExpanded by remember { mutableStateOf(false) }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    var selectedLanguage by remember { mutableStateOf("No Preference") }
    var customLanguageInput by remember { mutableStateOf("") }
    val working = state is SpotifyImportState.Running
    var invalid by remember { mutableStateOf(false) }
    val failed = invalid || state is SpotifyImportState.Failed
    val status = when (state) {
        is SpotifyImportState.Running -> if (state.total == 0) stringResource(R.string.spotify_import_fetching)
            else stringResource(R.string.spotify_import_matching, state.done, state.total)
        is SpotifyImportState.Failed -> state.message
        is SpotifyImportState.Finished -> state.message
        SpotifyImportState.Idle -> if (invalid) stringResource(R.string.spotify_import_invalid) else null
    }
    val unmatched = (state as? SpotifyImportState.Finished)?.missed?.takeIf { it.isNotEmpty() }

    fun start() {
        val id = SpotifyImporter.extractPlaylistId(link)
        if (id == null) {
            invalid = true
            return
        }
        val effectiveLanguage = if (selectedLanguage == "Manual / Other") {
            customLanguageInput.trim().ifBlank { null }
        } else {
            selectedLanguage
        }
        onStart(id, effectiveLanguage, privacy)
    }

    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss) {
        val finished = state is SpotifyImportState.Finished
        val message = when {
            unmatched != null -> stringResource(R.string.spotify_import_unmatched, unmatched.size)
            status != null -> status
            signedIn -> stringResource(R.string.spotify_import_description)
            else -> stringResource(R.string.spotify_import_description_local)
        }
        CompactAlertBody(
            title = stringResource(R.string.spotify_import_title),
            message = message,
            messageColor = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            if (unmatched != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    unmatched.forEach { track ->
                        Text(
                            text = if (track.artist.isBlank()) track.title else "${track.title} · ${track.artist}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (!finished) {
                CompactAlertField(
                    label = stringResource(R.string.spotify_import_link_label),
                    value = link,
                    onValueChange = {
                        link = it
                        invalid = false
                    },
                    placeholder = stringResource(R.string.spotify_import_hint),
                    enabled = !working,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (link.isNotBlank() && !working) start() }),
                )
                CompactAlertDisclosure(
                    label = stringResource(R.string.spotify_import_options),
                    expanded = optionsExpanded,
                    onToggle = { optionsExpanded = !optionsExpanded },
                )
                if (optionsExpanded) {
                    Text(
                        text = stringResource(R.string.spotify_import_language_preference),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IMPORT_LANGUAGES.forEach { lang ->
                            val selected = lang == selectedLanguage
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    .clickable(enabled = !working) {
                                        selectedLanguage = lang
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = lang,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    if (selectedLanguage == "Manual / Other") {
                        Spacer(Modifier.height(8.dp))
                        PillTextField(
                            value = customLanguageInput,
                            onValueChange = { customLanguageInput = it },
                            placeholder = stringResource(R.string.spotify_import_language_hint),
                            enabled = !working,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                        )
                    }
                    if (signedIn) {
                        Text(
                            text = stringResource(R.string.who_can_see_it),
                            modifier = Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PlaylistPrivacy.entries.forEach { option ->
                                val selected = option == privacy
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(percent = 50))
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant,
                                        )
                                        .clickable(enabled = !working) { privacy = option }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (state is SpotifyImportState.Finished) {
            val browseId = state.browseId
            if (browseId != null) {
                CompactAlertActions(
                    secondaryLabel = stringResource(R.string.done),
                    onSecondary = onDismiss,
                    primaryLabel = stringResource(R.string.open_playlist),
                    onPrimary = { onOpenPlaylist(browseId, state.title) },
                )
            } else {
                CompactAlertActions(primaryLabel = stringResource(R.string.done), onPrimary = onDismiss)
            }
        } else {
            CompactAlertActions(
                secondaryLabel = stringResource(if (working) R.string.spotify_import_background else R.string.cancel),
                onSecondary = onDismiss,
                primaryLabel = stringResource(R.string.spotify_import_button),
                onPrimary = ::start,
                primaryEnabled = link.isNotBlank() && !working,
            )
        }
    }
}
