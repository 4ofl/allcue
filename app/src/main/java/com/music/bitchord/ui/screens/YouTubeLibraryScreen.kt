package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.YouTubeLibrary
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.ShelfSkeleton
import com.music.bitchord.playback.QueueShuffle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun YouTubePlaylistScreen(
    account: String?,
    playlist: YouTubeLibrary.Playlist,
    onConnect: () -> Unit,
    currentSong: Song?,
    isPlaying: Boolean,
    onPlayTracks: (List<Song>, Int, String?) -> Unit,
    contentPadding: PaddingValues,
    songSort: SongSort,
    searching: Boolean,
    onSearchingChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var tracks by remember(account, playlist.id) { mutableStateOf<List<YouTubeLibrary.Track>?>(null) }
    var playlistComplete by remember(account, playlist.id) { mutableStateOf(false) }
    var nextPageToken by remember(account, playlist.id) { mutableStateOf<String?>(null) }
    var error by remember(account, playlist.id) { mutableStateOf<Int?>(null) }
    var attempt by remember(account, playlist.id) { mutableStateOf(0) }
    LaunchedEffect(account, playlist.id, attempt) {
        if (account == null) return@LaunchedEffect
        error = null
        try {
            when (val authorization = YouTubeLibrary.authorize(context, account)) {
                is YouTubeLibrary.Authorization.Consent -> error = R.string.youtube_reconnect
                is YouTubeLibrary.Authorization.Granted -> {
                    try {
                        tracks = YouTubeLibrary.tracks(
                            authorization.token,
                            playlist.id,
                            playlist.itemCount,
                            loadedTracks = tracks.orEmpty(),
                            pageToken = nextPageToken,
                        ) { loaded, nextPage ->
                            withContext(Dispatchers.Main.immediate) {
                                if (loaded.isNotEmpty()) tracks = loaded
                                nextPageToken = nextPage
                            }
                        }
                        nextPageToken = null
                        playlistComplete = true
                    } catch (failure: YouTubeLibrary.ApiFailure) {
                        if (failure.status == 401) YouTubeLibrary.clearToken(context, authorization.token)
                        throw failure
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: YouTubeLibrary.PlaylistEntriesUnavailable) {
            error = R.string.youtube_entries_unavailable
        } catch (failure: YouTubeLibrary.ApiFailure) {
            error = when (failure.status) {
                401 -> R.string.youtube_reconnect
                403 -> R.string.youtube_access_denied
                429 -> R.string.youtube_rate_limited
                else -> R.string.youtube_load_failed
            }
        } catch (_: Exception) {
            error = R.string.youtube_load_failed
        }
    }

    val problem = error
    val loaded = tracks
    val unavailable = stringResource(R.string.youtube_track_unavailable)
    val rows = remember(loaded, unavailable) {
        loaded.orEmpty().mapIndexed { index, track ->
            track.toPlayableSong() ?: Song(
                videoId = "youtube:entry:" + (track.id ?: index.toString()),
                setVideoId = track.id,
                title = track.title ?: unavailable,
                artist = track.owner.orEmpty(),
                thumbnailUrl = track.thumbnailUrl,
                localDateAddedSeconds = track.addedAt,
            )
        }
    }
    val canPlaySong: (Song) -> Boolean = { !it.videoId.startsWith("youtube:entry:") }
    val loadingMore = account != null && loaded != null && !playlistComplete && problem == null
    val loadedCount = loaded?.size
    val expectedCount = playlist.itemCount?.takeIf { !playlistComplete && it > 0 && it >= (loadedCount ?: 0) }
    val countLabel = loadedCount?.let { count ->
        if (expectedCount != null) {
            stringResource(R.string.youtube_playlist_loaded_count, count, expectedCount)
        } else {
            pluralStringResource(R.plurals.track_count_plural, count, count)
        }
    }
    val continuationToken = nextPageToken
    val playableCount = rows.count(canPlaySong)
    val statusNotice: (@Composable () -> Unit)? = when {
        account == null -> { { YouTubeLibraryConnectPrompt(onConnect) } }
        problem != null -> {
            {
                if (problem == R.string.youtube_reconnect) {
                    MessageState(
                        message = stringResource(problem),
                        actionLabel = stringResource(R.string.youtube_reconnect),
                        onAction = onConnect,
                    )
                } else {
                    MessageState(
                        message = stringResource(problem),
                        actionLabel = stringResource(R.string.retry),
                        onAction = { attempt++ },
                    )
                }
            }
        }
        loadingMore -> {
            {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
        }
        playlistComplete && loaded.isNullOrEmpty() -> { { MessageState(stringResource(R.string.youtube_empty_playlist)) } }
        else -> null
    }
    val notice: (@Composable () -> Unit)? = if (statusNotice != null || countLabel != null) {
        {
            Column {
                if (countLabel != null) {
                    Text(
                        countLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                }
                statusNotice?.invoke()
            }
        }
    } else null
    DetailScreen(
        page = DetailPage(
            browseId = YOUTUBE_PLAYLIST_PREFIX + playlist.id,
            title = playlist.title,
            subtitle = stringResource(R.string.search_source_youtube),
            thumbnailUrl = playlist.thumbnailUrl,
            songs = if (account != null && loaded == null && problem == null) UiState.Loading else UiState.Success(rows),
            type = BrowseType.PLAYLIST,
        ),
        currentSong = currentSong,
        isPlaying = isPlaying,
        onSongClick = { songs, index ->
            val queue = songs.filter(canPlaySong)
            val queueIndex = songs.take(index).count(canPlaySong)
            if (!playlistComplete) QueueShuffle.disableForNextQueue()
            onPlayTracks(queue, queueIndex, continuationToken.takeIf { queue.size == playableCount })
        },
        onSongLongPress = {},
        onSongSwipe = {},
        onShuffle = { songs ->
            val queue = songs.filter(canPlaySong)
            if (playlistComplete && queue.isNotEmpty()) {
                QueueShuffle.enableForNextQueue()
                onPlayTracks(queue, queue.indices.random(), null)
            }
        },
        onPlay = { songs ->
            val queue = songs.filter(canPlaySong)
            if (queue.isNotEmpty()) {
                QueueShuffle.disableForNextQueue()
                onPlayTracks(queue, 0, continuationToken)
            }
        },
        onSectionItemClick = {},
        onArtistClick = { _, _ -> },
        onAddSuggested = {},
        contentPadding = contentPadding,
        playlistNotice = notice,
        songSort = songSort,
        searching = searching,
        onSearchingChange = onSearchingChange,
        readOnly = true,
        canPlaySong = canPlaySong,
        shuffleEnabled = playlistComplete,
        noTrackMatchesMessage = if (loadingMore) stringResource(R.string.youtube_playlist_still_loading) else null,
    )
}

@Composable
private fun YouTubePlaylistCards(
    playlists: List<YouTubeLibrary.Playlist>,
    onShowAll: (HomeShelf) -> Unit,
    onOpen: (YouTubeLibrary.Playlist) -> Unit,
    emptyContent: (@Composable () -> Unit)? = null,
) {
    val title = stringResource(R.string.youtube_playlists_title)
    val byId = remember(playlists) { playlists.associateBy { it.id } }
    val items = playlists.map { playlist ->
        ShelfItem(
            title = playlist.title,
            subtitle = playlist.itemCount?.let { pluralStringResource(R.plurals.track_count_plural, it, it) }.orEmpty(),
            thumbnailUrl = playlist.thumbnailUrl,
            videoId = null,
            browseId = YOUTUBE_PLAYLIST_PREFIX + playlist.id,
        )
    }
    val librarySort by AppSettings.librarySort.collectAsStateWithLifecycle()
    val pinnedPlaylists by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
    val sourceShelf = remember(title, items) { HomeShelf(title, items) }
    val shelf = remember(sourceShelf, librarySort, pinnedPlaylists) {
        sourceShelf.sortedForLibrary(librarySort).pinnedFirst(pinnedPlaylists)
    }
    LibraryGridShelf(
        shelf = shelf,
        onItemClick = { item ->
            item.browseId?.removePrefix(YOUTUBE_PLAYLIST_PREFIX)?.let(byId::get)?.let(onOpen)
        },
        onItemLongPress = null,
        onShowAll = { onShowAll(sourceShelf) },
        emptyContent = emptyContent,
        pinnedPlaylists = pinnedPlaylists,
    )
}

@Composable
internal fun ConnectedYouTubePlaylistShelf(
    account: String,
    refreshing: Boolean,
    onReconnect: () -> Unit,
    onShowAll: (HomeShelf) -> Unit,
    onOpen: (YouTubeLibrary.Playlist) -> Unit,
) {
    val context = LocalContext.current
    var playlists by remember(account) { mutableStateOf<List<YouTubeLibrary.Playlist>?>(null) }
    var error by remember(account) { mutableStateOf<Int?>(null) }
    var attempt by remember(account) { mutableStateOf(0) }

    LaunchedEffect(account, refreshing, attempt) {
        if (refreshing) return@LaunchedEffect
        error = null
        try {
            when (val auth = YouTubeLibrary.authorize(context, account)) {
                is YouTubeLibrary.Authorization.Consent -> error = R.string.youtube_reconnect
                is YouTubeLibrary.Authorization.Granted -> {
                    try {
                        playlists = YouTubeLibrary.playlists(auth.token)
                    } catch (failure: YouTubeLibrary.ApiFailure) {
                        if (failure.status == 401) YouTubeLibrary.clearToken(context, auth.token)
                        throw failure
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: YouTubeLibrary.ApiFailure) {
            error = when (failure.status) {
                401 -> R.string.youtube_reconnect
                403 -> R.string.youtube_access_denied
                429 -> R.string.youtube_rate_limited
                else -> R.string.youtube_load_failed
            }
        } catch (_: Exception) {
            error = R.string.youtube_load_failed
        }
    }

    val entries = playlists.orEmpty()
    val problem = error
    if (playlists == null && problem == null) {
        ShelfSkeleton()
        return
    }
    YouTubePlaylistCards(entries, onShowAll, onOpen, emptyContent = {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
            Text(stringResource(problem ?: R.string.youtube_no_playlists))
            if (problem != null) YouTubeShelfRecovery(problem, onReconnect) { attempt++ }
        }
    })
    if (entries.isNotEmpty() && problem != null) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) {
            Text(stringResource(problem), style = MaterialTheme.typography.bodySmall)
            YouTubeShelfRecovery(problem, onReconnect) { attempt++ }
        }
    }
}

@Composable
private fun YouTubeShelfRecovery(problem: Int, onReconnect: () -> Unit, onRetry: () -> Unit) {
    val needsReconnect = problem == R.string.youtube_reconnect
    TextButton(onClick = if (needsReconnect) onReconnect else onRetry) {
        Text(stringResource(if (needsReconnect) R.string.youtube_reconnect else R.string.retry))
    }
}

@Composable
internal fun YouTubeLibraryConnectPrompt(onConnect: () -> Unit) {
    MessageState(
        message = stringResource(R.string.youtube_library_connect_prompt),
        actionLabel = stringResource(R.string.youtube_connect),
        onAction = onConnect,
    )
}
@Composable
internal fun YouTubePlaylistActions(
    browseId: String,
    searching: Boolean,
    onToggleSearch: () -> Unit,
    onOpenSort: () -> Unit,
) {
    val context = LocalContext.current
    val pins by AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
    val pinned = browseId in pins
    IconButton(onClick = onToggleSearch) {
        Icon(
            if (searching) Icons.Rounded.Close else BitChordIcons.Search,
            contentDescription = stringResource(if (searching) R.string.close_search else R.string.search_this_list),
        )
    }
    IconButton(onClick = onOpenSort) {
        Icon(Icons.Rounded.Sort, contentDescription = stringResource(R.string.sort_songs))
    }
    IconButton(onClick = {
        val nowPinned = AppSettings.togglePinnedPlaylist(browseId)
        if (!nowPinned && !pinned) {
            Toast.makeText(
                context,
                context.getString(R.string.pinned_playlist_limit, AppSettings.MAX_PINNED_PLAYLISTS),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }) {
        Icon(
            SfIcons.Pin,
            contentDescription = stringResource(if (pinned) R.string.unpin else R.string.pin),
            tint = if (pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}
