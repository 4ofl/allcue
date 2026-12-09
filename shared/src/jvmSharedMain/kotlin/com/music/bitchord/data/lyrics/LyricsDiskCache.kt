package com.music.bitchord.data.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import kotlin.math.abs

internal class LyricsDiskCache(private val directory: File) {
    @Serializable
    data class Key(
        val videoId: String,
        val title: String,
        val artist: String,
        val album: String?,
        val isrc: String?,
        val sequence: List<LyricsSource>,
        val prioritizeSyllableSync: Boolean,
    )

    @Serializable
    private data class Entry(
        val durationMs: Long,
        val savedAtMs: Long,
        val result: LyricsRepository.Result,
    )

    private val mutex = Mutex()

    suspend fun read(key: Key, durationMs: Long): LyricsRepository.Result? =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val file = fileFor(key)
                if (!file.isFile) return@withLock null
                val now = System.currentTimeMillis()
                val entry = try {
                    if (file.length() in 1L..MAX_ENTRY_BYTES) {
                        Json.decodeFromString<Entry>(file.readText()).takeIf {
                            now - it.savedAtMs in 0L..MAX_AGE_MS &&
                                it.result.lines.isNotEmpty() && it.result.source in key.sequence
                        }
                    } else null
                } catch (_: IOException) {
                    return@withLock null
                } catch (_: IllegalArgumentException) {
                    null
                }
                if (entry == null) {
                    file.delete()
                    return@withLock null
                }
                if (abs(durationMs - entry.durationMs) > DURATION_TOLERANCE_MS) return@withLock null
                file.setLastModified(now)
                entry.result
            }
        }

    suspend fun write(key: Key, durationMs: Long, result: LyricsRepository.Result) {
        if (result.lines.isEmpty()) return
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val entry = Entry(durationMs, System.currentTimeMillis(), result)
                val bytes = Json.encodeToString(entry).encodeToByteArray()
                if (bytes.size > MAX_ENTRY_BYTES) return@withLock
                if (!directory.isDirectory && !directory.mkdirs()) return@withLock
                val destination = fileFor(key)
                val temporary = File(directory, "${destination.nameWithoutExtension}.tmp")
                try {
                    temporary.writeBytes(bytes)
                    Files.move(temporary.toPath(), destination.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
                    trim()
                } catch (_: IOException) {
                    // Losing the cache must not interrupt the current lyrics lookup.
                } finally {
                    temporary.delete()
                }
            }
        }
    }

    private fun fileFor(key: Key): File {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(Json.encodeToString(key).encodeToByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(directory, "$hash.json")
    }

    private fun trim() {
        var kept = 0L
        directory.listFiles { file -> file.extension == "json" }
            ?.sortedByDescending(File::lastModified)
            ?.forEach { file ->
                val size = file.length()
                if (kept + size > MAX_CACHE_BYTES) file.delete() else kept += size
            }
    }

    private companion object {
        const val DURATION_TOLERANCE_MS = 2_000L
        const val MAX_ENTRY_BYTES = 512L * 1024
        const val MAX_CACHE_BYTES = 20L * 1024 * 1024
        const val MAX_AGE_MS = 30L * 24 * 60 * 60 * 1_000
    }
}
