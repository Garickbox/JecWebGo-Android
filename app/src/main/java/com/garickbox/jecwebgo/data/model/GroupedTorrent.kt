package com.garickbox.jecwebgo.data.model

import com.garickbox.jecwebgo.data.network.SequelRef
import com.garickbox.jecwebgo.data.network.TorrentItem

@androidx.compose.runtime.Immutable
data class GroupedTorrent(
    val cleanTitle: String,
    val year: String,
    val poster: String,
    val rating: Double,
    val genre: String,
    val description: String,
    val director: String,
    val actors: String,
    val mediaType: String = "movie",
    val slogan: String = "",
    val duration: Int = 0,
    val ageRating: String = "",
    val countries: String = "",
    val ratingImdb: Double = 0.0,
    val backdrop: String = "",
    val trailer: String = "",
    val sequels: List<SequelRef> = emptyList(),
    val nextEpisode: String = "",
    val nextEpisodeDate: String = "",
    val bestQuality: String = "",
    val hasHdr: Boolean = false,
    val items: List<TorrentItem>
) {
    val count: Int get() = items.size
    val maxSeeds: Int get() = items.maxOfOrNull { it.seeds } ?: 0
}
