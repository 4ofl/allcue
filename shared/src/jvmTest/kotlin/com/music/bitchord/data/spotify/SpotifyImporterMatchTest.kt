package com.music.bitchord.data.spotify

import com.music.bitchord.data.model.Song
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class SpotifyImporterMatchTest {
    @Test
    fun missingCmonEditIsReportedWhileTheOriginalStillImports() = runBlocking {
        val original = SpotifyImportTrack("Cmon", "Fred again.., Brian Eno")
        val edit = SpotifyImportTrack("Cmon (LATIN MAFIA & Fred edit)", "Fred again.., Brian Eno, LATIN MAFIA")
        val song = Song(videoId = "original", title = original.title, artist = original.artist, thumbnailUrl = null)
        for (language in listOf(null, "English")) {
            val positions = mutableListOf<UnmatchedSpotifyTrack>()
            val (songs, missed) = SpotifyImporter.resolveToSongs(
                listOf(edit, original), language,
                onProgress = { _, _ -> },
                onUnmatched = { positions += it },
                search = { listOf(song) },
            )
            assertEquals(listOf(UnmatchedSpotifyTrack(0, edit)), positions)
            assertEquals(listOf(song), songs)
            assertEquals(listOf(edit), missed)
        }
    }
}
