package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface DustoRoute {
    @Serializable
    data object Home : DustoRoute

    @Serializable
    data object Search : DustoRoute

    @Serializable
    data class SearchResults(val query: String) : DustoRoute

    @Serializable
    data class ArtistDetail(val artistId: String) : DustoRoute

    @Serializable
    data class AlbumDetail(val albumId: String) : DustoRoute

    @Serializable
    data class PlaylistDetail(
        val playlistId: String,
        val isCustom: Boolean = false
    ) : DustoRoute

    @Serializable
    data object FullPlayer : DustoRoute

    @Serializable
    data object Library : DustoRoute

    @Serializable
    data object Downloads : DustoRoute

    @Serializable
    data object Favorites : DustoRoute

    @Serializable
    data object History : DustoRoute

    @Serializable
    data object Profile : DustoRoute

    @Serializable
    data object Settings : DustoRoute

    @Serializable
    data object Equalizer : DustoRoute
}
