package com.collector.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

enum class MediaType { MOVIE, TV;
    val prefix: String get() = if (this == MOVIE) "movie" else "tv"
}

enum class ItemStatus { OWNED, WISHLIST }

enum class DiscFormat(val label: String) {
    DVD("DVD"), BLU_RAY("Blu-ray"), UHD_4K("4K UHD"), BLU_RAY_3D("3D Blu-ray"), DIGITAL("Digital Code"), OTHER("Other");
}

enum class DiscCondition(val label: String) {
    MINT("Mint"), VERY_GOOD("Very good"), GOOD("Good"), FAIR("Fair"), POOR("Poor")
}

fun titleKey(type: MediaType, tmdbId: Int) = "${type.prefix}:$tmdbId"

/** A movie or TV series, keyed by "movie:<tmdbId>" or "tv:<tmdbId>". Cached metadata from TMDB/OMDb. */
@Serializable
@Entity(tableName = "titles")
data class TitleEntity(
    @PrimaryKey val key: String,
    val mediaType: MediaType,
    val tmdbId: Int,
    val imdbId: String? = null,
    val title: String,
    val originalTitle: String? = null,
    val year: Int? = null,
    val tagline: String? = null,
    val overview: String? = null,
    val posterPath: String? = null,
    val backdropPath: String? = null,
    /** Movie runtime, or typical episode runtime for TV (minutes). */
    val runtime: Int? = null,
    val seasonCount: Int? = null,
    val episodeCount: Int? = null,
    /** Pipe-separated genre names. */
    val genres: String = "",
    val certification: String? = null,
    /** Director(s) for movies, creator(s) for TV. */
    val directors: String? = null,
    val tmdbRating: Double? = null,
    val imdbRating: Double? = null,
    val imdbVotes: String? = null,
    val rtScore: Int? = null,
    val metascore: Int? = null,
    val detailsFetchedAt: Long = 0,
    val ratingsFetchedAt: Long = 0,
) {
    val genreList: List<String> get() = genres.split('|').filter { it.isNotBlank() }
}

@Entity(
    tableName = "seasons",
    primaryKeys = ["titleKey", "seasonNumber"],
    foreignKeys = [ForeignKey(TitleEntity::class, ["key"], ["titleKey"], onDelete = ForeignKey.CASCADE)],
)
data class SeasonEntity(
    val titleKey: String,
    val seasonNumber: Int,
    val name: String,
    val episodeCount: Int?,
    val posterPath: String?,
    val year: Int?,
    val overview: String?,
)

@Entity(
    tableName = "credits",
    primaryKeys = ["titleKey", "personId", "role"],
    foreignKeys = [ForeignKey(TitleEntity::class, ["key"], ["titleKey"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("personId")],
)
data class CreditEntity(
    val titleKey: String,
    val personId: Int,
    val name: String,
    /** "Cast" or a crew job e.g. "Director", "Creator", "Screenplay". */
    val role: String,
    val character: String?,
    val profilePath: String?,
    val order: Int,
)

/** A physical copy the user owns (or wants). Synced to the cloud. */
@Serializable
@Entity(
    tableName = "collection_items",
    indices = [Index("titleKey"), Index("barcode")],
)
data class CollectionItemEntity(
    @PrimaryKey val id: String,
    val titleKey: String,
    val status: ItemStatus,
    val format: DiscFormat = DiscFormat.BLU_RAY,
    val edition: String? = null,
    /** Comma-separated season numbers this copy covers (TV only). Empty + completeSeries=false → unspecified. */
    val seasons: String = "",
    val completeSeries: Boolean = false,
    val region: String? = null,
    val barcode: String? = null,
    val discCount: Int? = null,
    val purchaseDate: Long? = null,
    val price: Double? = null,
    val condition: DiscCondition? = null,
    val location: String? = null,
    val tags: String = "",
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Tombstone for sync – deleted rows are hidden but retained so deletes propagate. */
    val deleted: Boolean = false,
) {
    val seasonNumbers: List<Int> get() = seasons.split(',').mapNotNull { it.trim().toIntOrNull() }.sorted()
    val tagList: List<String> get() = tags.split('|').map { it.trim() }.filter { it.isNotBlank() }
}

@Serializable
@Entity(tableName = "shelves")
data class ShelfEntity(
    @PrimaryKey val name: String,
    val sortOrder: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "custom_tags")
data class TagEntity(
    @PrimaryKey val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Daily second-hand market valuation snapshot for a specific physical copy. */
@Serializable
@Entity(
    tableName = "price_history",
    indices = [Index("itemId"), Index("recordedAt")],
)
data class PricePointEntity(
    @PrimaryKey val id: String, // "$itemId:$dayKey"
    val itemId: String,
    val dayKey: String,         // "yyyy-MM-dd" (UTC)
    val recordedAt: Long,
    val medianPrice: Double,
    val lowPrice: Double,
    val highPrice: Double,
    val sampleCount: Int,
    val currency: String,
    val source: String = "EBAY_USED",
)

@Entity(tableName = "barcode_cache")
data class BarcodeCacheEntity(
    @PrimaryKey val barcode: String,
    val rawTitle: String?,
    val titleKey: String?,
    val fetchedAt: Long = System.currentTimeMillis(),
)
