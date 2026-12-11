package com.collector.app.domain

import com.collector.app.data.local.BarcodeCacheEntity
import com.collector.app.data.local.BarcodeDao
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.MediaType
import com.collector.app.data.local.TitleDao
import com.collector.app.data.local.TitleEntity
import com.collector.app.data.remote.UpcItemDbApi
import com.collector.app.data.repository.CollectionRepository
import com.collector.app.data.repository.MissingApiKeyException
import com.collector.app.data.repository.SearchHit
import com.collector.app.data.repository.TitleRepository
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

sealed interface ScanOutcome {
    val barcode: String

    /** This exact barcode is already in the library/wishlist. */
    data class AlreadyCollected(
        override val barcode: String,
        val matches: List<Pair<TitleEntity?, CollectionItemEntity>>,
    ) : ScanOutcome

    /** Product identified; user picks the right title (first candidate is best guess). */
    data class Identified(
        override val barcode: String,
        val rawTitle: String?,
        val parsed: TitleCleaner.Parsed?,
        val candidates: List<SearchHit>,
        /** Confirmed match from a previous scan, if any. */
        val confirmedKey: String?,
        /** Copies of the best/confirmed title already collected under a different barcode. */
        val otherCopies: List<CollectionItemEntity>,
    ) : ScanOutcome

    /** Barcode databases don't know this product – fall back to manual search. */
    data class Unknown(override val barcode: String, val reason: String) : ScanOutcome
}

@Singleton
class BarcodeLookup @Inject constructor(
    private val collection: CollectionRepository,
    private val titleDao: TitleDao,
    private val barcodeDao: BarcodeDao,
    private val upc: UpcItemDbApi,
    private val titles: TitleRepository,
) {
    private data class UpcLookupData(val primaryTitle: String?, val offerTitles: List<String>)

    suspend fun resolve(barcode: String): ScanOutcome {
        val code = normalize(barcode)

        val owned = collection.findByBarcode(code)
        if (owned.isNotEmpty()) {
            return ScanOutcome.AlreadyCollected(code, owned.map { titleDao.get(it.titleKey) to it })
        }

        val cached = barcodeDao.get(code)
        val lookupData = if (cached?.rawTitle != null) {
            UpcLookupData(cached.rawTitle, emptyList())
        } else {
            lookupUpc(code).getOrElse { e ->
                if (e is CancellationException) throw e
                return ScanOutcome.Unknown(code, "Lookup failed: ${e.message ?: "network error"}")
            }
        }

        var rawTitle = lookupData.primaryTitle
        var extraTitles = lookupData.offerTitles
        if (cached == null) barcodeDao.upsert(BarcodeCacheEntity(code, rawTitle, null))

        if (rawTitle.isNullOrBlank() && cached?.titleKey == null) {
            return ScanOutcome.Unknown(code, "No product found for this barcode")
        }

        var parsed = rawTitle?.let { mergeHints(TitleCleaner.parse(it), extraTitles) }
        var candidates = if (rawTitle != null && parsed != null) {
            searchSafely(rawTitle, parsed, extraTitles)
        } else {
            emptyList()
        }

        // If an older unconfirmed cache entry still yields 0 TMDB matches, refresh UPC offers once.
        if (candidates.isEmpty() && cached != null && cached.titleKey == null && extraTitles.isEmpty()) {
            lookupUpc(code).getOrNull()?.let { fresh ->
                val freshTitle = fresh.primaryTitle ?: rawTitle
                if (!freshTitle.isNullOrBlank()) {
                    rawTitle = freshTitle
                    extraTitles = fresh.offerTitles
                    barcodeDao.upsert(BarcodeCacheEntity(code, rawTitle, null))
                    parsed = mergeHints(TitleCleaner.parse(freshTitle), extraTitles)
                    candidates = searchSafely(freshTitle, parsed!!, extraTitles)
                }
            }
        }

        val confirmed = cached?.titleKey
        val bestKey = confirmed ?: candidates.firstOrNull()?.key
        val otherCopies = bestKey?.let { collection.forTitle(it) }.orEmpty()
        return ScanOutcome.Identified(code, rawTitle, parsed, candidates, confirmed, otherCopies)
    }

    /** Remember the user's choice so future scans of this barcode are instant. */
    suspend fun confirm(barcode: String, rawTitle: String?, key: String) {
        barcodeDao.upsert(BarcodeCacheEntity(normalize(barcode), rawTitle, key))
    }

    private suspend fun lookupUpc(code: String): Result<UpcLookupData> = runCatching {
        val resp = upc.lookup(code)
        val itemTitle = resp.items.firstNotNullOfOrNull { it.title?.takeIf(String::isNotBlank) }
        val offerTitles = resp.items
            .flatMap { it.offers }
            .mapNotNull { it.title?.trim()?.takeIf(String::isNotBlank) }
            .distinct()
        val primary = itemTitle ?: offerTitles.firstOrNull()
        UpcLookupData(
            primaryTitle = primary,
            offerTitles = offerTitles.filter { it != primary },
        )
    }

    private fun mergeHints(primary: TitleCleaner.Parsed, extraTitles: List<String>): TitleCleaner.Parsed {
        var acc = primary
        for (extra in extraTitles) {
            val p = TitleCleaner.parse(extra)
            acc = acc.copy(
                year = acc.year ?: p.year,
                format = acc.format ?: p.format,
                edition = acc.edition ?: p.edition,
                region = acc.region ?: p.region,
                seasons = if (acc.seasons.isEmpty() && !acc.completeSeries) p.seasons else acc.seasons,
                completeSeries = acc.completeSeries || (acc.seasons.isEmpty() && p.completeSeries),
            )
        }
        return acc
    }

    private suspend fun searchSafely(
        rawTitle: String,
        parsed: TitleCleaner.Parsed,
        extraTitles: List<String>,
    ): List<SearchHit> = try {
        searchFor(rawTitle, parsed, extraTitles)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private suspend fun searchFor(
        rawTitle: String,
        p: TitleCleaner.Parsed,
        extraTitles: List<String>,
    ): List<SearchHit> {
        val queries = TitleCleaner.candidateQueries(rawTitle, extraTitles)
        for (q in queries) {
            val collected = linkedMapOf<String, SearchHit>()

            searchQuerySafely(q, null).forEach { collected.putIfAbsent(it.key, it) }

            if (p.looksLikeTv) {
                searchQuerySafely(q, MediaType.TV).forEach { collected.putIfAbsent(it.key, it) }
            } else if (p.year != null) {
                // Keep year-filtered hits alongside unconstrained multi-search so reissue years never block matches.
                searchQuerySafely(q, MediaType.MOVIE, p.year).forEach { collected.putIfAbsent(it.key, it) }
            }

            if (collected.isNotEmpty()) {
                return rankHits(collected.values.toList(), q, p).take(12)
            }
        }
        return emptyList()
    }

    private suspend fun searchQuerySafely(
        query: String,
        type: MediaType?,
        year: Int? = null,
    ): List<SearchHit> = try {
        titles.search(query, type, year)
    } catch (e: CancellationException) {
        throw e
    } catch (e: MissingApiKeyException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private fun rankHits(
        hits: List<SearchHit>,
        matchedQuery: String,
        parsed: TitleCleaner.Parsed,
    ): List<SearchHit> {
        val normPrimary = normalizeTitle(parsed.query)
        val normQuery = normalizeTitle(matchedQuery)

        return hits.sortedByDescending { hit ->
            var score = 0.0
            val normHit = normalizeTitle(hit.title)
            if (normHit == normPrimary || normHit == normQuery) {
                score += 100.0
            } else if (normHit.startsWith(normQuery) || normQuery.startsWith(normHit)) {
                score += 50.0
            } else if (normHit.contains(normQuery)) {
                score += 30.0
            }

            if (parsed.year != null && hit.year != null) {
                score += when {
                    hit.year == parsed.year -> 50.0
                    abs(hit.year - parsed.year) == 1 -> 30.0
                    hit.year < parsed.year -> 10.0
                    else -> 0.0
                }
            }

            score += when {
                parsed.looksLikeTv && hit.mediaType == MediaType.TV -> 40.0
                !parsed.looksLikeTv && hit.mediaType == MediaType.MOVIE -> 15.0
                else -> 0.0
            }

            score + (hit.rating ?: 0.0)
        }
    }

    private fun normalizeTitle(t: String): String =
        t.lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    companion object {
        /** UPC-A codes are often reported as 13-digit EAN with a leading 0 – canonicalise to EAN-13. */
        fun normalize(raw: String): String {
            val digits = raw.filter { it.isDigit() }
            return if (digits.length == 12) "0$digits" else digits.ifEmpty { raw.trim() }
        }
    }
}
