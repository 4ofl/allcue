package com.music.bitchord.ui

import com.music.bitchord.data.innertube.InnertubeParser
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.stats.ArtistFacts
import com.music.bitchord.data.model.ShelfLayout

private const val HOME_SHELF_LIMIT = 12
private val chartTitle = Regex("""\b(trending|charts?|biggest hits|top music videos|hits today|today.s hits)\b""", RegexOption.IGNORE_CASE)
private val nonMusicVideo = Regex("""\b(vlog|podcast|reaction|interview|tutorial|shorts)\b""", RegexOption.IGNORE_CASE)

internal fun HomeShelf.isChartShelf(): Boolean = chartTitle.containsMatchIn(title)

internal fun ShelfItem.homeFeedbackId(): String? = (browseId ?: videoId)?.removePrefix("VL")

internal fun homeMusicShelves(
    shelves: List<HomeShelf>,
    albumsTitle: String,
    mixesTitle: String,
    videosTitle: String,
    recentArtists: List<String>,
    genreById: Map<String, String>,
    dismissed: Set<String>,
): List<HomeShelf> {
    val music = shelves.filterNot { it.isChartShelf() }
    val albums = music.asSequence().flatMap { it.items.asSequence() }.filter { item ->
        val id = item.browseId.orEmpty().removePrefix("VL")
        id.startsWith("MPRE") || id.startsWith("OLAK")
    }.toList()

    val mixes = music.asSequence().flatMap { shelf ->
        val namedMix = shelf.title.contains("mix", ignoreCase = true)
        shelf.items.asSequence().filter { item ->
            val id = item.browseId.orEmpty().removePrefix("VL")
            id.startsWith("RD") || ((namedMix || item.homeFeedbackId()?.let { it in genreById } == true) && id.startsWith("PL"))
        }
    }.toList()

    val videos = music.asSequence()
        .filter { it.title.contains("music video", ignoreCase = true) }
        .flatMap { it.items.asSequence() }
        .filter { video ->
            video.isVideo && video.videoId != null && video.subtitle.isNotBlank() &&
                !nonMusicVideo.containsMatchIn(video.title)
        }.toList()

    return listOf(
        HomeShelf(albumsTitle, rankHomeItems(albums, recentArtists, genreById, dismissed)),
        HomeShelf(mixesTitle, rankHomeItems(mixes, recentArtists, genreById, dismissed, hasArtist = false)),
        HomeShelf(videosTitle, rankHomeItems(videos, recentArtists, genreById, dismissed), layout = ShelfLayout.VIDEO),
    ).filter { it.items.isNotEmpty() }
}

/** Prefer familiar artists, then diversify each shelf by genre and limit repeated artists. */
internal fun rankHomeItems(
    items: List<ShelfItem>,
    recentArtists: List<String>,
    genreById: Map<String, String>,
    dismissed: Set<String>,
    hasArtist: Boolean = true,
): List<ShelfItem> {
    val artistCounts = recentArtists.groupingBy { it.trim().lowercase() }.eachCount()
    val genreCounts = recentArtists.flatMap(ArtistFacts::genresFor).groupingBy { it.lowercase() }.eachCount()
    data class Pick(val item: ShelfItem, val artist: String, val genre: String, val affinity: Int)

    val pool = items.mapNotNull { item ->
        val id = item.homeFeedbackId()?.takeUnless { it in dismissed } ?: return@mapNotNull null
        val artist = if (hasArtist) InnertubeParser.artistFromSubtitle(item.subtitle).trim() else ""
        val genre = (genreById[id] ?: ArtistFacts.genresFor(artist).firstOrNull()).orEmpty().lowercase()
        val affinity = artistCounts.getOrDefault(artist.lowercase(), 0) * 3 + genreCounts.getOrDefault(genre, 0)
        Pick(item, artist.lowercase(), genre, affinity)
    }.distinctBy { it.item.homeFeedbackId() }.toMutableList()

    val artistUse = mutableMapOf<String, Int>()
    val genreUse = mutableMapOf<String, Int>()
    return buildList {
        repeat(HOME_SHELF_LIMIT) {
            val pick = pool.asSequence()
                .filter { it.artist.isBlank() || artistUse.getOrDefault(it.artist, 0) < 2 }
                .maxWithOrNull(compareBy<Pick> {
                    it.affinity + if (it.genre.isBlank()) 0 else 2 - 3 * genreUse.getOrDefault(it.genre, 0)
                }.thenBy { it.item.homeFeedbackId().hashCode() })
                ?: return@buildList
            pool.remove(pick)
            artistUse[pick.artist] = artistUse.getOrDefault(pick.artist, 0) + 1
            genreUse[pick.genre] = genreUse.getOrDefault(pick.genre, 0) + 1
            add(pick.item)
        }
    }
}
