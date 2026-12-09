package com.music.bitchord

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.SpotifyImportTrack
import com.music.bitchord.data.spotify.UnmatchedSpotifyTrack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpotifyPlaylistRepairTest {
    private fun song(id: String) = Song(id, id, "Artist", null)

    @Test
    fun repeatedMissesCanBeRepairedInEitherOrder() {
        val track = SpotifyImportTrack("Edit", "Artist")
        val playlist = LocalPlaylist(
            id = "test",
            title = "Playlist",
            songs = listOf(song("first"), song("middle"), song("last")),
            unmatched = listOf(UnmatchedSpotifyTrack(1, track), UnmatchedSpotifyTrack(3, track)),
        )
        val secondFixed = checkNotNull(playlist.withReplacement(3, song("edit")))
        val bothFixed = checkNotNull(secondFixed.withReplacement(1, song("edit")))
        assertEquals(listOf("first", "middle", "edit", "last"), secondFixed.songs.map { it.videoId })
        assertEquals(listOf("first", "edit", "middle", "edit", "last"), bothFixed.songs.map { it.videoId })
        assertEquals(emptyList<UnmatchedSpotifyTrack>(), bothFixed.unmatched)
        assertNull(bothFixed.withReplacement(1, song("edit")))
    }
}
