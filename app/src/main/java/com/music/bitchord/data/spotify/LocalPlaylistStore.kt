package com.music.bitchord.data.spotify

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class LocalPlaylist(
    val id: String,
    val title: String,
    val songs: List<Song>,
    val importPaused: Boolean = false,
    val unmatched: List<UnmatchedSpotifyTrack> = emptyList(),
) {
    val browseId: String get() = "local:playlist:$id"

    internal fun withReplacement(position: Int, song: Song): LocalPlaylist? {
        if (unmatched.none { it.position == position }) return null
        val earlierMisses = unmatched.count { it.position < position }
        val songs = this.songs.toMutableList()
        songs.add((position - earlierMisses).coerceIn(0, songs.size), song)
        return copy(songs = songs, unmatched = unmatched.filterNot { it.position == position })
    }

}

object LocalPlaylistStore {
    private const val PREF_NAME = "bitchord_local_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private lateinit var prefs: SharedPreferences

    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists = _playlists.asStateFlow()

    private val _importDraft = MutableStateFlow<LocalPlaylist?>(null)
    val importDraft = _importDraft.asStateFlow()

    fun showImportDraft(playlist: LocalPlaylist?) {
        _importDraft.value = playlist
    }

    fun pauseImportDraft() {
        _importDraft.value = _importDraft.value?.copy(importPaused = true)
    }

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        load()
    }

    private fun load() {
        if (!this::prefs.isInitialized) return
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return
        runCatching {
            val list = mutableListOf<LocalPlaylist>()
            val jsonArray = JSONArray(raw)
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                val id = obj.getString("id")
                val title = obj.getString("title")
                val songsArray = obj.getJSONArray("songs")
                val songs = mutableListOf<Song>()
                for (j in 0 until songsArray.length()) {
                    val sObj = songsArray.getJSONObject(j)
                    val song = Song(
                        videoId = sObj.optString("videoId", ""),
                        title = sObj.optString("title", ""),
                        artist = sObj.optString("artist", ""),
                        thumbnailUrl = sObj.optString("thumbnailUrl", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        durationText = sObj.optString("durationText", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        artistId = sObj.optString("artistId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        albumId = sObj.optString("albumId", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        albumName = sObj.optString("albumName", null).takeIf { !it.isNullOrBlank() && it != "null" },
                        isVideo = sObj.optBoolean("isVideo", false),
                    )
                    songs.add(song)
                }
                val unmatched = buildList {
                    val rows = obj.optJSONArray("unmatched") ?: return@buildList
                    for (index in 0 until rows.length()) {
                        val row = rows.getJSONObject(index)
                        add(UnmatchedSpotifyTrack(row.getInt("position"),
                            SpotifyImportTrack(row.getString("title"), row.getString("artist"))))
                    }
                }
                list.add(LocalPlaylist(id, title, songs, unmatched = unmatched))
            }
            _playlists.value = list
        }
    }

    fun savePlaylist(
        title: String,
        songs: List<Song>,
        importId: String? = null,
        unmatched: List<UnmatchedSpotifyTrack>? = null,
    ): LocalPlaylist {
        val id = importId ?: "sp_local_" + System.currentTimeMillis()
        val previous = _playlists.value.firstOrNull { it.id == id }
        val playlist = LocalPlaylist(id, title, songs, unmatched = unmatched ?: previous?.unmatched.orEmpty())
        val updated = listOf(playlist) + _playlists.value.filterNot { it.id == id }
        persist(updated, durable = importId != null)
        _playlists.value = updated
        return playlist
    }

    fun deletePlaylist(id: String) {
        val updated = _playlists.value.filterNot { it.id == id || it.browseId == id || it.id == id.removePrefix("local:playlist:") }
        _playlists.value = updated
        persist(updated)
    }

    fun renamePlaylist(id: String, newTitle: String) {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        val updated = _playlists.value.map {
            if (it.id == cleanId || it.id == id || it.browseId == id) {
                it.copy(title = newTitle)
            } else it
        }
        _playlists.value = updated
        persist(updated)
    }

    /**
     * Takes one row of [song] out of the playlist at [browseId]. The first
     * copy, when the playlist holds it twice: rows here carry no per-row id
     * to say which copy was picked, and they play the same either way.
     */
    fun removeSong(browseId: String, song: Song) {
        val updated = _playlists.value.map { playlist ->
            if (playlist.browseId != browseId) return@map playlist
            val index = playlist.songs.indexOfFirst { it.videoId == song.videoId }
            if (index < 0) return@map playlist
            var sourcePosition = index
            for (miss in playlist.unmatched.sortedBy { it.position }) {
                if (miss.position <= sourcePosition) sourcePosition++
            }
            playlist.copy(
                songs = playlist.songs.filterIndexed { i, _ -> i != index },
                unmatched = playlist.unmatched.map {
                    if (it.position > sourcePosition) it.copy(position = it.position - 1) else it
                },
            )
        }
        _playlists.value = updated
        persist(updated)
    }

    fun replaceUnmatched(browseId: String, position: Int, song: Song): LocalPlaylist? {
        val playlist = _playlists.value.firstOrNull { it.browseId == browseId } ?: return null
        val updated = playlist.withReplacement(position, song) ?: return null
        val all = _playlists.value.map { if (it.id == playlist.id) updated else it }
        persist(all, durable = true)
        _playlists.value = all
        return updated
    }

    fun getPlaylist(id: String): LocalPlaylist? {
        val cleanId = id.removePrefix("local:playlist:").removePrefix("VL")
        return _importDraft.value?.takeIf { it.id == cleanId }
            ?: _playlists.value.firstOrNull { it.id == cleanId || it.browseId == id }
    }

    private fun persist(list: List<LocalPlaylist>, durable: Boolean = false) {
        if (!this::prefs.isInitialized) return
        runCatching {
            val jsonArray = JSONArray()
            for (playlist in list) {
                val pObj = JSONObject()
                pObj.put("id", playlist.id)
                pObj.put("title", playlist.title)
                val songsArray = JSONArray()
                for (song in playlist.songs) {
                    val sObj = JSONObject()
                    sObj.put("videoId", song.videoId)
                    sObj.put("title", song.title)
                    sObj.put("artist", song.artist)
                    sObj.put("thumbnailUrl", song.thumbnailUrl)
                    sObj.put("durationText", song.durationText)
                    sObj.put("artistId", song.artistId)
                    sObj.put("albumId", song.albumId)
                    sObj.put("albumName", song.albumName)
                    sObj.put("isVideo", song.isVideo)
                    songsArray.put(sObj)
                }
                pObj.put("songs", songsArray)
                if (playlist.unmatched.isNotEmpty()) {
                    val unmatched = JSONArray()
                    playlist.unmatched.forEach { entry ->
                        unmatched.put(JSONObject().apply {
                            put("position", entry.position)
                            put("title", entry.track.title)
                            put("artist", entry.track.artist)
                        })
                    }
                    pObj.put("unmatched", unmatched)
                }
                jsonArray.put(pObj)
            }
            val edit = prefs.edit().putString(KEY_PLAYLISTS, jsonArray.toString())
            if (durable) check(edit.commit()) { "Could not save the imported playlist." } else edit.apply()
        }.onFailure { if (durable) throw it }
    }
}
