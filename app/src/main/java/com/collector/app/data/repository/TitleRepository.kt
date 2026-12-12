package com.collector.app.data.repository

import com.collector.app.data.local.CreditEntity
import com.collector.app.data.local.MediaType
import com.collector.app.data.local.SeasonEntity
import com.collector.app.data.local.TitleDao
import com.collector.app.data.local.TitleEntity
import com.collector.app.data.local.titleKey
import com.collector.app.data.remote.OmdbApi
import com.collector.app.data.remote.TmdbApi
import com.collector.app.data.remote.TmdbCredits
import com.collector.app.data.remote.TmdbMovieDetails
import com.collector.app.data.remote.TmdbSearchResult
import com.collector.app.data.remote.TmdbTvDetails
import com.collector.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/** Lightweight search result shown in pickers. */
data class SearchHit(
    val mediaType: MediaType,
    val tmdbId: Int,
    val title: String,
    val year: Int?,
    val posterPath: String?,
    val overview: String?,
    val rating: Double?,
) {
    val key get() = titleKey(mediaType, tmdbId)
}

data class PersonCredit(
    val mediaType: MediaType,
    val tmdbId: Int,
    val title: String,
    val year: Int?,
    val posterPath: String?,
    val role: String?,
    val inCollection: Boolean,
) {
    val key get() = titleKey(mediaType, tmdbId)
}

data class PersonDetails(
    val id: Int,
    val name: String,
    val biography: String?,
    val birthday: String?,
    val deathday: String?,
    val placeOfBirth: String?,
    val profilePath: String?,
    val knownFor: String?,
    val imdbId: String?,
    val credits: List<PersonCredit>,
)

class MissingApiKeyException(service: String) : IllegalStateException("$service API key not set – add it in Settings")

internal fun yearOf(date: String?): Int? = date?.take(4)?.toIntOrNull()

@Singleton
class TitleRepository @Inject constructor(
    private val tmdb: TmdbApi,
    private val omdb: OmdbApi,
    private val dao: TitleDao,
    private val settings: SettingsRepository,
) {
    private suspend fun requireTmdb() {
        if (!settings.current().hasTmdbKey) throw MissingApiKeyException("TMDB")
    }

    fun observe(key: String): Flow<TitleEntity?> = dao.observe(key)
    fun observeCredits(key: String): Flow<List<CreditEntity>> = dao.observeCredits(key)
    fun observeSeasons(key: String): Flow<List<SeasonEntity>> = dao.observeSeasons(key)

    suspend fun search(query: String, type: MediaType? = null, year: Int? = null): List<SearchHit> {
        requireTmdb()
        if (query.isBlank()) return emptyList()
        val results = when (type) {
            MediaType.MOVIE -> tmdb.searchMovie(query, year).results.map { it.copy(mediaType = "movie") }
            MediaType.TV -> tmdb.searchTv(query, year).results.map { it.copy(mediaType = "tv") }
            null -> tmdb.searchMulti(query).results
        }
        return results.mapNotNull { it.toHit() }
    }

    suspend fun trending(): List<SearchHit> {
        requireTmdb()
        return tmdb.trending().results.mapNotNull { it.toHit() }
    }

    private fun TmdbSearchResult.toHit(): SearchHit? {
        val type = when (mediaType) {
            "movie" -> MediaType.MOVIE
            "tv" -> MediaType.TV
            else -> return null
        }
        return SearchHit(
            mediaType = type,
            tmdbId = id,
            title = title ?: name ?: return null,
            year = yearOf(releaseDate ?: firstAirDate),
            posterPath = posterPath,
            overview = overview,
            rating = voteAverage,
        )
    }

    /**
     * Ensures a title is present locally with full details, credits, seasons and ratings.
     * Re-fetches when [force] is set or cached data is older than [maxAgeMs].
     */
    suspend fun ensure(type: MediaType, tmdbId: Int, force: Boolean = false, maxAgeMs: Long = WEEK): TitleEntity {
        val key = titleKey(type, tmdbId)
        val existing = dao.get(key)
        val now = System.currentTimeMillis()
        var title = existing
        if (title == null || force || now - title.detailsFetchedAt > maxAgeMs) {
            requireTmdb()
            title = when (type) {
                MediaType.MOVIE -> storeMovie(tmdb.movie(tmdbId), existing)
                MediaType.TV -> storeTv(tmdb.tv(tmdbId), existing)
            }
        }
        if (force || now - title.ratingsFetchedAt > maxAgeMs) {
            title = refreshRatings(title)
        }
        return title
    }

    suspend fun ensure(key: String, force: Boolean = false): TitleEntity {
        val (type, id) = parseKey(key)
        return ensure(type, id, force)
    }

    private suspend fun refreshRatings(title: TitleEntity): TitleEntity {
        val omdbKey = settings.current().omdbApiKey
        val imdbId = title.imdbId
        if (omdbKey.isBlank() || imdbId.isNullOrBlank() || !IMDB_TITLE_ID_REGEX.matches(imdbId)) return title
        return runCatching {
            val r = omdb.byImdbId(imdbId, omdbKey)
            if (r.response != "True") return title
            val rt = r.ratings.firstOrNull { it.source.contains("Rotten", true) }?.value?.removeSuffix("%")?.toIntOrNull()
            title.copy(
                imdbRating = r.imdbRating?.toDoubleOrNull(),
                imdbVotes = r.imdbVotes?.takeIf { it != "N/A" },
                rtScore = rt,
                metascore = r.metascore?.toIntOrNull(),
                ratingsFetchedAt = System.currentTimeMillis(),
            ).also { dao.upsert(it) }
        }.getOrDefault(title)
    }

    private suspend fun storeMovie(m: TmdbMovieDetails, existing: TitleEntity?): TitleEntity {
        val key = titleKey(MediaType.MOVIE, m.id)
        val cert = m.releaseDates?.results?.let { list ->
            (list.firstOrNull { it.country == "GB" } ?: list.firstOrNull { it.country == "US" })
                ?.releaseDates?.firstOrNull { !it.certification.isNullOrBlank() }?.certification
        }
        val directors = m.credits?.crew?.filter { it.job == "Director" }?.joinToString(", ") { it.name }
        val entity = TitleEntity(
            key = key,
            mediaType = MediaType.MOVIE,
            tmdbId = m.id,
            imdbId = m.imdbId,
            title = m.title,
            originalTitle = m.originalTitle?.takeIf { it != m.title },
            year = yearOf(m.releaseDate),
            tagline = m.tagline?.takeIf { it.isNotBlank() },
            overview = m.overview,
            posterPath = m.posterPath,
            backdropPath = m.backdropPath,
            runtime = m.runtime?.takeIf { it > 0 },
            genres = m.genres.joinToString("|") { it.name },
            certification = cert,
            directors = directors?.takeIf { it.isNotBlank() },
            tmdbRating = m.voteAverage?.takeIf { it > 0 },
            detailsFetchedAt = System.currentTimeMillis(),
        ).withRatingsFrom(existing)
        dao.upsert(entity)
        storeCredits(key, m.credits, creators = emptyList())
        return entity
    }

    private suspend fun storeTv(t: TmdbTvDetails, existing: TitleEntity?): TitleEntity {
        val key = titleKey(MediaType.TV, t.id)
        val cert = t.contentRatings?.results?.let { list ->
            (list.firstOrNull { it.country == "GB" } ?: list.firstOrNull { it.country == "US" })?.rating
        }
        val entity = TitleEntity(
            key = key,
            mediaType = MediaType.TV,
            tmdbId = t.id,
            imdbId = t.externalIds?.imdbId,
            title = t.name,
            originalTitle = t.originalName?.takeIf { it != t.name },
            year = yearOf(t.firstAirDate),
            tagline = t.tagline?.takeIf { it.isNotBlank() },
            overview = t.overview,
            posterPath = t.posterPath,
            backdropPath = t.backdropPath,
            runtime = t.episodeRunTime.firstOrNull(),
            seasonCount = t.numberOfSeasons,
            episodeCount = t.numberOfEpisodes,
            genres = t.genres.joinToString("|") { it.name },
            certification = cert?.takeIf { it.isNotBlank() },
            directors = t.createdBy.joinToString(", ") { it.name }.takeIf { it.isNotBlank() },
            tmdbRating = t.voteAverage?.takeIf { it > 0 },
            detailsFetchedAt = System.currentTimeMillis(),
        ).withRatingsFrom(existing)
        dao.upsert(entity)
        dao.clearSeasons(key)
        dao.insertSeasons(t.seasons.map {
            SeasonEntity(key, it.seasonNumber, it.name ?: "Season ${it.seasonNumber}", it.episodeCount, it.posterPath, yearOf(it.airDate), it.overview)
        })
        storeCredits(key, t.credits, creators = t.createdBy.map { CreditEntity(key, it.id, it.name, "Creator", null, it.profilePath, -1) })
        return entity
    }

    private fun TitleEntity.withRatingsFrom(old: TitleEntity?) = if (old == null) this else copy(
        imdbRating = old.imdbRating, imdbVotes = old.imdbVotes, rtScore = old.rtScore,
        metascore = old.metascore, ratingsFetchedAt = old.ratingsFetchedAt,
    )

    private suspend fun storeCredits(key: String, credits: TmdbCredits?, creators: List<CreditEntity>) {
        dao.clearCredits(key)
        val cast = credits?.cast.orEmpty().take(40).map {
            CreditEntity(key, it.id, it.name, "Cast", it.character, it.profilePath, it.order)
        }
        val keyJobs = listOf("Director", "Screenplay", "Writer", "Novel", "Producer", "Original Music Composer", "Director of Photography", "Editor")
        val crew = credits?.crew.orEmpty()
            .filter { it.job in keyJobs }
            .sortedBy { keyJobs.indexOf(it.job) }
            .take(20)
            .mapIndexed { i, c -> CreditEntity(key, c.id, c.name, c.job ?: "Crew", null, c.profilePath, 1000 + i) }
        dao.insertCredits((creators + cast + crew).distinctBy { Triple(it.titleKey, it.personId, it.role) })
    }

    suspend fun person(id: Int): PersonDetails {
        requireTmdb()
        val p = tmdb.person(id)
        val collected = dao.collectedKeysForPerson(id).toSet()
        val all = (p.combinedCredits?.cast.orEmpty().map { it to it.character } +
            p.combinedCredits?.crew.orEmpty().map { it to it.job })
        val credits = all.mapNotNull { (c, role) ->
            val type = when (c.mediaType) { "movie" -> MediaType.MOVIE; "tv" -> MediaType.TV; else -> return@mapNotNull null }
            PersonCredit(
                mediaType = type,
                tmdbId = c.id,
                title = c.title ?: c.name ?: return@mapNotNull null,
                year = yearOf(c.releaseDate ?: c.firstAirDate),
                posterPath = c.posterPath,
                role = role?.takeIf { it.isNotBlank() },
                inCollection = titleKey(type, c.id) in collected,
            ) to (c.popularity ?: 0.0)
        }
            .groupBy { it.first.key }
            .map { (_, list) ->
                val first = list.first().first
                first.copy(role = list.mapNotNull { it.first.role }.distinct().joinToString(" / ").ifBlank { null }) to list.maxOf { it.second }
            }
            .sortedWith(compareByDescending<Pair<PersonCredit, Double>> { it.first.inCollection }.thenByDescending { it.first.year ?: 0 })
            .map { it.first }
        return PersonDetails(p.id, p.name, p.biography?.takeIf { it.isNotBlank() }, p.birthday, p.deathday, p.placeOfBirth,
            p.profilePath, p.knownForDepartment, p.imdbId, credits)
    }

    companion object {
        const val WEEK = 7L * 24 * 60 * 60 * 1000
        internal val IMDB_TITLE_ID_REGEX = Regex("^tt\\d{5,12}$")
        internal val IMDB_PERSON_ID_REGEX = Regex("^nm\\d{5,12}$")

        fun parseKey(key: String): Pair<MediaType, Int> {
            val parts = key.split(':', limit = 3)
            require(parts.size == 2) { "Invalid title key: $key" }
            val type = when (parts[0]) {
                "movie" -> MediaType.MOVIE
                "tv" -> MediaType.TV
                else -> throw IllegalArgumentException("Invalid title key: $key")
            }
            val id = parts[1].toIntOrNull()?.takeIf { it > 0 }
                ?: throw IllegalArgumentException("Invalid title key: $key")
            return type to id
        }
    }
}
