package com.collector.app.data.remote

import retrofit2.http.Field
import retrofit2.http.FormUrlEncoded
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Url

interface TmdbApi {
    @GET("search/multi")
    suspend fun searchMulti(
        @Query("query") query: String,
        @Query("page") page: Int = 1,
        @Query("include_adult") includeAdult: Boolean = false,
    ): TmdbPage<TmdbSearchResult>

    @GET("search/movie")
    suspend fun searchMovie(
        @Query("query") query: String,
        @Query("year") year: Int? = null,
    ): TmdbPage<TmdbSearchResult>

    @GET("search/tv")
    suspend fun searchTv(
        @Query("query") query: String,
        @Query("first_air_date_year") year: Int? = null,
    ): TmdbPage<TmdbSearchResult>

    @GET("trending/all/week")
    suspend fun trending(): TmdbPage<TmdbSearchResult>

    @GET("movie/{id}")
    suspend fun movie(
        @Path("id") id: Int,
        @Query("append_to_response") append: String = "credits,release_dates",
    ): TmdbMovieDetails

    @GET("tv/{id}")
    suspend fun tv(
        @Path("id") id: Int,
        @Query("append_to_response") append: String = "credits,external_ids,content_ratings",
    ): TmdbTvDetails

    @GET("person/{id}")
    suspend fun person(
        @Path("id") id: Int,
        @Query("append_to_response") append: String = "combined_credits",
    ): TmdbPerson

    companion object {
        const val BASE_URL = "https://api.themoviedb.org/3/"
        const val IMAGE_BASE = "https://image.tmdb.org/t/p/"

        fun poster(path: String?, size: String = "w342") = path?.let { "$IMAGE_BASE$size$it" }
        fun backdrop(path: String?, size: String = "w1280") = path?.let { "$IMAGE_BASE$size$it" }
        fun profile(path: String?, size: String = "w185") = path?.let { "$IMAGE_BASE$size$it" }
    }
}

interface OmdbApi {
    @GET("/")
    suspend fun byImdbId(
        @Query("i") imdbId: String,
        @Query("apikey") apiKey: String,
    ): OmdbResponse

    companion object {
        const val BASE_URL = "https://www.omdbapi.com/"
    }
}

interface UpcItemDbApi {
    /** Free trial endpoint – no key, ~100 requests/day per IP. */
    @GET("prod/trial/lookup")
    suspend fun lookup(@Query("upc") upc: String): UpcLookupResponse

    companion object {
        const val BASE_URL = "https://api.upcitemdb.com/"
    }
}

interface EbayAuthApi {
    @FormUrlEncoded
    @POST
    suspend fun token(
        @Url url: String,
        @Header("Authorization") basicAuth: String,
        @Field("grant_type") grantType: String = "client_credentials",
        @Field("scope") scope: String = "https://api.ebay.com/oauth/api_scope",
    ): EbayTokenResponse

    companion object {
        const val BASE_URL = "https://api.ebay.com/"
        const val SANDBOX_BASE_URL = "https://api.sandbox.ebay.com/"
    }
}

interface EbayBrowseApi {
    @GET
    suspend fun search(
        @Url url: String,
        @Header("Authorization") bearer: String,
        @Header("X-EBAY-C-MARKETPLACE-ID") marketplaceId: String,
        @Query("gtin") gtin: String? = null,
        @Query("q") query: String? = null,
        @Query("category_ids") categoryIds: String? = null,
        @Query("filter") filter: String? = null,
        @Query("sort") sort: String? = null,
        @Query("limit") limit: Int = 50,
    ): EbaySearchResponse
}
