package com.music.bitchord.data.spotify

import android.content.Context
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.playback.LastPlayed.StoredTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

@Serializable
internal data class SpotifyImportCheckpoint(
    val playlistId: String,
    val language: String?,
    val privacy: PlaylistPrivacy,
    val accountId: String?,
    val jobId: String = UUID.randomUUID().toString(),
    val title: String? = null,
    val tracks: List<SpotifyImportTrack> = emptyList(),
    val completed: Int = 0,
    val matches: List<StoredTrack> = emptyList(),
    val missed: List<SpotifyImportTrack> = emptyList(),
    val unmatchedPositions: List<UnmatchedSpotifyTrack> = emptyList(),
    val publishing: Boolean = false,
)

internal class SpotifyImportCheckpointStore(context: Context) {
    private val prefs = context.getSharedPreferences("allcue_spotify_import", Context.MODE_PRIVATE)

    suspend fun load(): SpotifyImportCheckpoint? = withContext(Dispatchers.IO) {
        prefs.getString("job", null)?.let { Json.decodeFromString<SpotifyImportCheckpoint>(it) }
    }

    suspend fun save(job: SpotifyImportCheckpoint?) = withContext(Dispatchers.IO) {
        val encoded = job?.let { Json.encodeToString(SpotifyImportCheckpoint.serializer(), it) }
        check(prefs.edit().putString("job", encoded).commit()) { "Could not save playlist import progress." }
    }
}
