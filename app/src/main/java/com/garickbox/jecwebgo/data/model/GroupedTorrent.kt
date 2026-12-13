package com.garickbox.jecwebgo.data.model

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
    val items: List<TorrentItem>
) {
    val count: Int get() = items.size
    val maxSeeds: Int get() = items.maxOfOrNull { it.seeds } ?: 0
}
