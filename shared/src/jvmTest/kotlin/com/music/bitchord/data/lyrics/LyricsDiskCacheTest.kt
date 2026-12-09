package com.music.bitchord.data.lyrics

import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LyricsDiskCacheTest {
    private val directory: File = createTempDirectory("allcue-lyrics").toFile()
    private val key = LyricsDiskCache.Key(
        videoId = "recording-id",
        title = "Track",
        artist = "Artist",
        album = "Album",
        isrc = null,
        sequence = listOf(LyricsSource.LYRICS_PLUS, LyricsSource.LRCLIB),
        prioritizeSyllableSync = true,
    )
    private val result = LyricsRepository.Result(
        LyricsSource.LYRICS_PLUS,
        listOf(
            LyricLine(
                timeMs = 1_200,
                text = "hello",
                words = listOf(
                    LyricWord(
                        startMs = 1_200,
                        endMs = 2_200,
                        text = "hello",
                        syllables = listOf(
                            LyricSyllable(1_200, 1_700, 0, 3),
                            LyricSyllable(1_700, 2_200, 3, 5),
                        ),
                    ),
                ),
                sungUntilMs = 2_200,
                background = LyricLine(1_750, "oh"),
                alignment = LyricAlignment.End,
            ),
        ),
    )

    @AfterTest
    fun cleanUp() {
        directory.deleteRecursively()
    }

    @Test
    fun `a new cache instance restores provider and timing from disk`() = runBlocking {
        LyricsDiskCache(directory).write(key, 200_000, result)

        assertEquals(result, LyricsDiskCache(directory).read(key, 200_800))
    }

    @Test
    fun `different recordings and source preferences miss the cache`() = runBlocking {
        val cache = LyricsDiskCache(directory)
        cache.write(key, 200_000, result)

        assertNull(cache.read(key.copy(videoId = "edit-id"), 200_000))
        assertNull(cache.read(key.copy(isrc = "new-recording"), 200_000))
        assertNull(cache.read(key, 210_000))
        assertNull(cache.read(key.copy(sequence = listOf(LyricsSource.LRCLIB)), 200_000))
        assertNull(cache.read(key.copy(sequence = key.sequence.reversed()), 200_000))
        assertNull(cache.read(key.copy(prioritizeSyllableSync = false), 200_000))
    }

    @Test
    fun `empty and corrupt entries allow a fresh fetch`() = runBlocking {
        val cache = LyricsDiskCache(directory)
        cache.write(key, 200_000, result.copy(lines = emptyList()))
        assertNull(cache.read(key, 200_000))

        cache.write(key, 200_000, result)
        directory.listFiles()!!.single().writeText("invalid JSON")
        assertNull(cache.read(key, 200_000))

        cache.write(key, 200_000, result)
        assertEquals(result, cache.read(key, 200_000))
    }
}
