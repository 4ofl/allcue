package com.music.bitchord.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.UnmatchedSpotifyTrack
import kotlinx.coroutines.CancellationException

@Composable
internal fun SpotifyPlaylistRepair(
    unmatched: List<UnmatchedSpotifyTrack>,
    onReplace: (Int, Song) -> Boolean,
) {
    if (unmatched.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<UnmatchedSpotifyTrack?>(null) }
    TextButton(onClick = { open = true }, modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(stringResource(R.string.spotify_repair_count, unmatched.size))
    }
    if (!open) return

    fun dismiss() {
        selected = null
        open = false
    }

    val target = selected
    if (target == null) {
        AlertDialog(
            onDismissRequest = ::dismiss,
            title = { Text(stringResource(R.string.spotify_repair_title)) },
            text = {
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(unmatched, key = { it.position }) { entry ->
                        RepairTrackRow(entry.track.title, entry.track.artist) { selected = entry }
                    }
                }
            },
            confirmButton = { TextButton(onClick = ::dismiss) { Text(stringResource(R.string.done)) } },
        )
        return
    }

    val initialQuery = "${target.track.title} ${target.track.artist}".trim()
    var query by remember(target) { mutableStateOf(initialQuery) }
    var submitted by remember(target) { mutableStateOf(initialQuery) }
    var attempt by remember(target) { mutableStateOf(0) }
    var results by remember(target) { mutableStateOf<List<Song>>(emptyList()) }
    var loading by remember(target) { mutableStateOf(true) }
    var searchFailed by remember(target) { mutableStateOf(false) }
    var saveFailed by remember(target) { mutableStateOf(false) }
    LaunchedEffect(target, attempt) {
        loading = true
        searchFailed = false
        results = emptyList()
        val result = YtMusicRepository.search(submitted, SearchFilter.SONGS)
        result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        searchFailed = result.isFailure
        results = result.getOrNull().orEmpty().filterIsInstance<SearchResult.Track>().map { it.song }
        loading = false
    }
    AlertDialog(
        onDismissRequest = { selected = null },
        title = { Text(target.track.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(target.track.artist, style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.search)) },
                    singleLine = true,
                )
                val status = when {
                    saveFailed -> R.string.spotify_repair_save_failed
                    loading -> R.string.spotify_repair_searching
                    searchFailed -> R.string.spotify_repair_search_failed
                    results.isEmpty() -> R.string.spotify_repair_no_results
                    else -> R.string.spotify_repair_choose
                }
                Text(stringResource(status), style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(results) { song ->
                        val subtitle = listOfNotNull(song.artist, song.albumName, song.durationText)
                            .filter { it.isNotBlank() }.joinToString(" · ")
                        RepairTrackRow(song.title, subtitle) {
                            if (runCatching { onReplace(target.position, song) }.getOrDefault(false)) {
                                selected = null
                            } else {
                                saveFailed = true
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = query.isNotBlank(),
                onClick = {
                    submitted = query.trim()
                    saveFailed = false
                    attempt++
                },
            ) { Text(stringResource(R.string.search)) }
        },
        dismissButton = {
            TextButton(onClick = { selected = null }) { Text(stringResource(R.string.cancel)) }
        },
    )
}

@Composable
private fun RepairTrackRow(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        if (subtitle.isNotBlank()) {
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
