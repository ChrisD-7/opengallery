package com.chris.metwallpaper.model

data class Artwork(
    val id: String,
    val source: String,
    val sourceLabel: String,
    val title: String,
    val artist: String,
    val date: String,
    val medium: String,
    val imageUrl: String,
    val fullImageUrl: String,
    val objectURL: String,
    val width: Int,
    val height: Int,
)

enum class ArtSource(val id: String, val label: String) {
    MET("met", "The Met"),
    CMA("cma", "Cleveland Museum"),
    LOC("loc", "Library of Congress"),
    SMITHSONIAN("smithsonian", "Smithsonian");

    companion object {
        fun fromId(id: String?): ArtSource? = entries.firstOrNull { it.id == id }
    }
}

val CURATED_THEMES: List<String> = listOf(
    "Renaissance",
    "Baroque",
    "Impressionism",
    "Portraits",
    "Japanese Prints",
    "Landscapes",
    "Botanical",
    "Classical",
)

enum class WallpaperTarget(val key: String, val label: String) {
    BOTH("both", "Both"),
    HOME("home", "Home"),
    LOCK("lock", "Lock");

    companion object {
        fun fromKey(key: String?): WallpaperTarget =
            entries.firstOrNull { it.key == key } ?: BOTH
    }
}

enum class RotationOrder(val key: String, val label: String) {
    RANDOM("random", "Random"),
    SEQUENTIAL("sequential", "Sequential");

    companion object {
        fun fromKey(key: String?): RotationOrder =
            entries.firstOrNull { it.key == key } ?: RANDOM
    }
}
