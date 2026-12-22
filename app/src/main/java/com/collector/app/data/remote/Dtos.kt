package com.collector.app.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------- TMDB ----------

@Serializable
data class TmdbPage<T>(
    val page: Int = 1,
    val results: List<T> = emptyList(),
    @SerialName("total_pages") val totalPages: Int = 1,
)

@Serializable
data class TmdbSearchResult(
    val id: Int,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    val popularity: Double? = null,
)

@Serializable
data class TmdbGenre(val id: Int, val name: String)

@Serializable
data class TmdbCast(
    val id: Int,
    val name: String,
    val character: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    val order: Int = 999,
)

@Serializable
data class TmdbCrew(
    val id: Int,
    val name: String,
    val job: String? = null,
    val department: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
data class TmdbCredits(
    val cast: List<TmdbCast> = emptyList(),
    val crew: List<TmdbCrew> = emptyList(),
)

@Serializable
data class TmdbExternalIds(@SerialName("imdb_id") val imdbId: String? = null)

@Serializable
data class TmdbReleaseDateEntry(val certification: String? = null, val type: Int? = null)

@Serializable
data class TmdbReleaseDateCountry(
    @SerialName("iso_3166_1") val country: String,
    @SerialName("release_dates") val releaseDates: List<TmdbReleaseDateEntry> = emptyList(),
)

@Serializable
data class TmdbReleaseDates(val results: List<TmdbReleaseDateCountry> = emptyList())

@Serializable
data class TmdbContentRating(@SerialName("iso_3166_1") val country: String, val rating: String? = null)

@Serializable
data class TmdbContentRatings(val results: List<TmdbContentRating> = emptyList())

@Serializable
data class TmdbMovieDetails(
    val id: Int,
    val title: String,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    val tagline: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val runtime: Int? = null,
    val genres: List<TmdbGenre> = emptyList(),
    @SerialName("vote_average") val voteAverage: Double? = null,
    val credits: TmdbCredits? = null,
    @SerialName("release_dates") val releaseDates: TmdbReleaseDates? = null,
)

@Serializable
data class TmdbCreator(
    val id: Int,
    val name: String,
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
data class TmdbSeasonSummary(
    @SerialName("season_number") val seasonNumber: Int,
    val name: String? = null,
    @SerialName("episode_count") val episodeCount: Int? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("air_date") val airDate: String? = null,
    val overview: String? = null,
)

@Serializable
data class TmdbTvDetails(
    val id: Int,
    val name: String,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    val tagline: String? = null,
    val overview: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    @SerialName("episode_run_time") val episodeRunTime: List<Int> = emptyList(),
    @SerialName("number_of_seasons") val numberOfSeasons: Int? = null,
    @SerialName("number_of_episodes") val numberOfEpisodes: Int? = null,
    val genres: List<TmdbGenre> = emptyList(),
    @SerialName("vote_average") val voteAverage: Double? = null,
    @SerialName("created_by") val createdBy: List<TmdbCreator> = emptyList(),
    val seasons: List<TmdbSeasonSummary> = emptyList(),
    val credits: TmdbCredits? = null,
    @SerialName("external_ids") val externalIds: TmdbExternalIds? = null,
    @SerialName("content_ratings") val contentRatings: TmdbContentRatings? = null,
)

@Serializable
data class TmdbPersonCredit(
    val id: Int,
    @SerialName("media_type") val mediaType: String? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    val character: String? = null,
    val job: String? = null,
    val popularity: Double? = null,
)

@Serializable
data class TmdbCombinedCredits(
    val cast: List<TmdbPersonCredit> = emptyList(),
    val crew: List<TmdbPersonCredit> = emptyList(),
)

@Serializable
data class TmdbPerson(
    val id: Int,
    val name: String,
    val biography: String? = null,
    val birthday: String? = null,
    val deathday: String? = null,
    @SerialName("place_of_birth") val placeOfBirth: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("known_for_department") val knownForDepartment: String? = null,
    @SerialName("imdb_id") val imdbId: String? = null,
    @SerialName("combined_credits") val combinedCredits: TmdbCombinedCredits? = null,
)

// ---------- OMDb ----------

@Serializable
data class OmdbRating(@SerialName("Source") val source: String, @SerialName("Value") val value: String)

@Serializable
data class OmdbResponse(
    @SerialName("Response") val response: String = "False",
    @SerialName("Error") val error: String? = null,
    @SerialName("imdbRating") val imdbRating: String? = null,
    @SerialName("imdbVotes") val imdbVotes: String? = null,
    @SerialName("Metascore") val metascore: String? = null,
    @SerialName("Ratings") val ratings: List<OmdbRating> = emptyList(),
)

// ---------- UPCitemdb ----------

@Serializable
data class UpcOffer(
    val title: String? = null,
    val merchant: String? = null,
)

@Serializable
data class UpcItem(
    val ean: String? = null,
    val upc: String? = null,
    val title: String? = null,
    val brand: String? = null,
    val category: String? = null,
    val description: String? = null,
    val offers: List<UpcOffer> = emptyList(),
)

@Serializable
data class UpcLookupResponse(
    val code: String? = null,
    val message: String? = null,
    val items: List<UpcItem> = emptyList(),
)

// ---------- eBay ----------

@Serializable
data class EbayTokenResponse(
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_in") val expiresIn: Long = 7200,
    @SerialName("token_type") val tokenType: String = "Application Access Token",
)

@Serializable
data class EbayMoney(
    val value: String? = null,
    val currency: String? = null,
)

@Serializable
data class EbayShippingOption(
    val shippingCost: EbayMoney? = null,
)

@Serializable
data class EbayItemLocation(
    val country: String? = null,
)

@Serializable
data class EbayItemSummary(
    val itemId: String? = null,
    val title: String? = null,
    val price: EbayMoney? = null,
    val shippingOptions: List<EbayShippingOption> = emptyList(),
    val itemLocation: EbayItemLocation? = null,
    val condition: String? = null,
    val conditionId: String? = null,
    val itemWebUrl: String? = null,
)

@Serializable
data class EbaySearchResponse(
    val total: Int = 0,
    val itemSummaries: List<EbayItemSummary> = emptyList(),
)
