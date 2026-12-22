package com.collector.app.data.repository

import com.collector.app.data.local.CollectionDao
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.DiscFormat
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.MediaType
import com.collector.app.data.local.PriceHistoryDao
import com.collector.app.data.local.PricePointEntity
import com.collector.app.data.local.TitleDao
import com.collector.app.data.local.TitleEntity
import com.collector.app.data.remote.EbayAuthApi
import com.collector.app.data.remote.EbayBrowseApi
import com.collector.app.data.remote.EbayItemSummary
import com.collector.app.data.remote.EbaySearchResponse
import com.collector.app.data.settings.EbayMarketplace
import com.collector.app.data.settings.SettingsRepository
import com.collector.app.data.sync.SyncScheduler
import com.collector.app.domain.BarcodeLookup
import com.collector.app.domain.PriceAnalytics
import com.collector.app.domain.PriceEstimate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import retrofit2.HttpException
import java.security.MessageDigest
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton

class MissingEbayKeysException : IllegalStateException(
    "eBay Client ID and Client Secret not set — configure them in Settings",
)

class EbaySandboxNoListingsException : IllegalStateException(
    "eBay Sandbox (SBX) keys are active — eBay's test environment has no real listings. Switch to Production (PRD) keys in Settings for live prices.",
)

data class RefreshAllResult(
    val total: Int,
    val updated: Int,
    val noListings: Int,
    val failed: Int,
    val lastError: String? = null,
)

internal object EbayPricingHelpers {
    const val FILTER_USED_BUY_NOW = "conditions:{USED},buyingOptions:{FIXED_PRICE}"
    const val FILTER_USED_ALL = "conditions:{USED}"
    const val SORT_PRICE_ASC = "price"

    private val STOP_WORDS = setOf("the", "a", "an", "of", "and", "in", "on", "at", "to", "for", "by")
    private val JUNK_LISTING_REGEX = Regex(
        """from the (producers|makers|creators|director|team) of|mix\s*&\s*match|build your own|plenty of choices|pick\s*(?:&|and)?\s*mix|pick your|choose (?:from|your)|multi[- ]?listing|job\s?lot|empty case|case only|slipcover only|no disc|\bsigned\b|autograph|press kit|\bposter\b""",
        RegexOption.IGNORE_CASE,
    )
    private val BUNDLE_KEYWORD_REGEX = Regex(
        """\b(trilogy|quadrilogy|anthology|box\s?set|boxset|bundle|double feature|triple feature|multi[- ]?pack|film set|movie set|film box|collection)\b|\b\d+\s*(?:film|movie|blu[- ]?ray|dvd)\s*(?:set|pack|box|collection)\b|\b\d+\s*blu[- ]?rays?\b|\b[4-9]\s*discs?\b|\bincl\.|\bincluding\b""",
        RegexOption.IGNORE_CASE,
    )
    private val SLASH_MULTI_TITLE_REGEX = Regex("""[a-z]{3,}\s*/\s*[a-z]{3,}""", RegexOption.IGNORE_CASE)
    private val FORMAT_SLASH_REGEX = Regex(
        """blu[- ]?ray\s*/\s*dvd|dvd\s*/\s*blu[- ]?ray|4k\s*/\s*blu[- ]?ray|uhd\s*/\s*blu[- ]?ray|digital\s*/|region\s*[a-c0-9]\s*/""",
        RegexOption.IGNORE_CASE,
    )
    private val STEELBOOK_WANT_REGEX = Regex("""steel\s?book""", RegexOption.IGNORE_CASE)
    private val COLLECTOR_WANT_REGEX = Regex(
        """collector|limited|criterion|arrow|exclusive|mediabook|slip|box\s?set|special|ultimate""",
        RegexOption.IGNORE_CASE,
    )
    private val BUNDLE_WANT_REGEX = Regex(
        """trilogy|collection|anthology|box\s?set|boxset|saga|complete""",
        RegexOption.IGNORE_CASE,
    )
    private val STEELBOOK_LISTING_REGEX = Regex(
        """steel\s?book|everythingblu|manta lab|blufans|kimchidvd|novamedia|filmarena|hdzeta|lenti|lenticular|full\s?slip|one click""",
        RegexOption.IGNORE_CASE,
    )
    private val DISC_ONLY_REGEX = Regex("""\bdisc only\b|\bno case\b""", RegexOption.IGNORE_CASE)
    private val IMPORT_REGEX = Regex(
        """\b(us|german|french|italian|spanish|japanese|korean|australian|canadian)\s+import\b""",
        RegexOption.IGNORE_CASE,
    )
    private val FORMAT_4K_REGEX = Regex("""\b4k\b|ultra\s?hd|\buhd\b""", RegexOption.IGNORE_CASE)
    private val FORMAT_3D_REGEX = Regex("""\b3d\b""", RegexOption.IGNORE_CASE)
    private val FORMAT_BLU_REGEX = Regex("""blu[- ]?ray|bluray|\bbd\b""", RegexOption.IGNORE_CASE)
    private val FORMAT_DVD_REGEX = Regex("""\bdvd\b""", RegexOption.IGNORE_CASE)
    private val PREFIX_SEPARATOR_REGEX = Regex("""[,&]|\band\b""", RegexOption.IGNORE_CASE)

    fun domesticFilter(baseFilter: String, marketplace: EbayMarketplace): String =
        "$baseFilter,itemLocationCountry:${marketplace.countryCode}"

    fun formatHttpError(code: Int, rawBody: String?): String {
        val detail = rawBody
            ?.takeIf { it.isNotBlank() }
            ?.let { body ->
                runCatching {
                    val obj = Json.parseToJsonElement(body).jsonObject
                    obj["error_description"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: obj["errors"]?.jsonArray?.firstOrNull()?.jsonObject?.let { first ->
                            first["longMessage"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                                ?: first["message"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        }
                        ?: obj["error"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                }.getOrNull()
            }
        return if (!detail.isNullOrBlank()) {
            "eBay API error ($code): $detail"
        } else {
            "eBay API error (HTTP $code)"
        }
    }

    fun formatHint(format: DiscFormat?): String = when (format) {
        DiscFormat.UHD_4K -> "4K UHD"
        DiscFormat.BLU_RAY -> "Blu-ray"
        DiscFormat.BLU_RAY_3D -> "3D Blu-ray"
        DiscFormat.DVD -> "DVD"
        else -> "Blu-ray"
    }

    fun extractListingTotals(
        summaries: List<EbayItemSummary>,
        marketplace: EbayMarketplace,
    ): List<Double> = summaries.mapNotNull { listingTotal(it, marketplace) }

    private fun listingTotal(item: EbayItemSummary, marketplace: EbayMarketplace): Double? {
        val price = item.price ?: return null
        if (!price.currency.equals(marketplace.currencyCode, ignoreCase = true)) return null
        val base = price.value?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
        val ship = item.shippingOptions.firstOrNull()?.shippingCost
        val shipVal = if (ship?.currency.equals(marketplace.currencyCode, ignoreCase = true)) {
            ship?.value?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        } else {
            0.0
        }
        return base + shipVal
    }

    private fun titleTokens(rawTitle: String): List<String> {
        val cleaned = rawTitle.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").trim()
        val all = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        val significant = all.filter { it.length >= 2 && it !in STOP_WORDS }
        return significant.ifEmpty { all }
    }

    private fun isPrefixMultiFilm(listingTitle: String, rawTitle: String, firstToken: String): Boolean {
        val lowerTitle = rawTitle.lowercase()
        if (lowerTitle.contains(',') || lowerTitle.contains('&') || Regex("""\band\b""").containsMatchIn(lowerTitle)) {
            return false
        }
        val lowerListing = listingTitle.lowercase()
        val idx = lowerListing.indexOf(lowerTitle).takeIf { it >= 0 }
            ?: Regex("""\b${Regex.escape(firstToken)}\b""").find(lowerListing)?.range?.first
            ?: return false
        if (idx <= 0) return false
        val prefix = lowerListing.substring(0, idx)
        return PREFIX_SEPARATOR_REGEX.containsMatchIn(prefix)
    }

    fun filterAndExtractListingTotals(
        summaries: List<EbayItemSummary>,
        marketplace: EbayMarketplace,
        title: String? = null,
        format: DiscFormat? = null,
        edition: String? = null,
        isTvOrBoxSet: Boolean = false,
        applyTitleFilter: Boolean = false,
    ): List<Double> {
        if (!applyTitleFilter) return extractListingTotals(summaries, marketplace)

        val cleanTitle = title?.trim().orEmpty()
        val tokens = if (cleanTitle.isNotBlank()) titleTokens(cleanTitle) else emptyList()
        val normEdition = edition.orEmpty()
        val wantsSteelbook = STEELBOOK_WANT_REGEX.containsMatchIn(normEdition)
        val wantsCollector = COLLECTOR_WANT_REGEX.containsMatchIn(normEdition)
        val wantsBundle = isTvOrBoxSet ||
            BUNDLE_WANT_REGEX.containsMatchIn(cleanTitle) ||
            BUNDLE_WANT_REGEX.containsMatchIn(normEdition)

        val strict = mutableListOf<Double>()
        val relaxed = mutableListOf<Double>()

        for (item in summaries) {
            val total = listingTotal(item, marketplace) ?: continue
            val listingTitle = item.title?.trim().orEmpty()

            if (listingTitle.isBlank()) {
                strict += total
                relaxed += total
                continue
            }

            // 1. Always reject multi-variation pickers, job lots, empty cases, signed merch, and "from the makers of".
            if (JUNK_LISTING_REGEX.containsMatchIn(listingTitle)) continue

            // 2. Require all significant title tokens when we know the title.
            if (tokens.isNotEmpty()) {
                val lowerListing = listingTitle.lowercase()
                val matchesAll = tokens.all { tok ->
                    Regex("""\b${Regex.escape(tok)}\b""").containsMatchIn(lowerListing)
                }
                if (!matchesAll) continue
            }

            // 3. Reject multi-film bundles / trilogies / box sets unless the item itself is one.
            if (!wantsBundle) {
                if (BUNDLE_KEYWORD_REGEX.containsMatchIn(listingTitle)) continue
                val strippedFormats = FORMAT_SLASH_REGEX.replace(listingTitle, " ")
                if (SLASH_MULTI_TITLE_REGEX.containsMatchIn(strippedFormats)) continue
                if (tokens.isNotEmpty() && isPrefixMultiFilm(listingTitle, cleanTitle, tokens.first())) continue
            }

            // 4. Format fidelity.
            if (format != null) {
                val has4k = FORMAT_4K_REGEX.containsMatchIn(listingTitle)
                val has3d = FORMAT_3D_REGEX.containsMatchIn(listingTitle)
                val hasBlu = FORMAT_BLU_REGEX.containsMatchIn(listingTitle)
                val hasDvd = FORMAT_DVD_REGEX.containsMatchIn(listingTitle)
                val formatMismatch = when (format) {
                    DiscFormat.UHD_4K -> !has4k
                    DiscFormat.BLU_RAY_3D -> !has3d
                    DiscFormat.BLU_RAY -> has4k || has3d || (hasDvd && !hasBlu)
                    DiscFormat.DVD -> has4k || hasBlu
                    else -> false
                }
                if (formatMismatch) continue
            }

            val isSteelbook = STEELBOOK_LISTING_REGEX.containsMatchIn(listingTitle)
            val isDiscOnly = DISC_ONLY_REGEX.containsMatchIn(listingTitle)
            val isImport = IMPORT_REGEX.containsMatchIn(listingTitle)

            if (wantsSteelbook && !isSteelbook) continue

            relaxed += total
            if ((!wantsSteelbook && isSteelbook) || isDiscOnly || (!wantsCollector && isImport)) {
                continue
            }
            strict += total
        }

        return if (strict.size >= 2) strict else relaxed
    }

    suspend fun searchUsedPrices(
        barcode: String?,
        title: String?,
        format: DiscFormat?,
        marketplace: EbayMarketplace,
        edition: String? = null,
        isTvOrBoxSet: Boolean = false,
        search: suspend (gtin: String?, query: String?, categoryIds: String?, filter: String?, sort: String?) -> EbaySearchResponse,
    ): List<Double> {
        val gtinPrices = mutableListOf<Double>()
        val cleanDigits = barcode?.let(BarcodeLookup::normalize)?.filter(Char::isDigit).orEmpty()
        val hasTitle = !title.isNullOrBlank()
        if (cleanDigits.isNotBlank()) {
            val gtinVariants = buildList {
                add(cleanDigits)
                if (cleanDigits.length == 13 && cleanDigits.startsWith('0')) add(cleanDigits.drop(1))
            }
            val domesticBuyNow = domesticFilter(FILTER_USED_BUY_NOW, marketplace)
            for (gtin in gtinVariants) {
                val resp = try {
                    search(gtin, null, null, domesticBuyNow, SORT_PRICE_ASC)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    if (e.code() == 400) continue
                    throw e
                }
                gtinPrices += filterAndExtractListingTotals(
                    summaries = resp.itemSummaries,
                    marketplace = marketplace,
                    title = title,
                    format = format,
                    edition = edition,
                    isTvOrBoxSet = isTvOrBoxSet,
                    applyTitleFilter = hasTitle,
                )
                if (gtinPrices.size >= 2) return gtinPrices
            }
            if (gtinPrices.size == 1) {
                val domesticAll = domesticFilter(FILTER_USED_ALL, marketplace)
                val expanded = mutableListOf<Double>()
                for (gtin in gtinVariants) {
                    val resp = try {
                        search(gtin, null, null, domesticAll, SORT_PRICE_ASC)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: HttpException) {
                        if (e.code() == 400) continue
                        throw e
                    }
                    expanded += filterAndExtractListingTotals(
                        summaries = resp.itemSummaries,
                        marketplace = marketplace,
                        title = title,
                        format = format,
                        edition = edition,
                        isTvOrBoxSet = isTvOrBoxSet,
                        applyTitleFilter = hasTitle,
                    )
                    if (expanded.size >= 2) return expanded
                }
                if (expanded.size > gtinPrices.size) return expanded
                return gtinPrices
            }
        }

        val cleanTitle = title?.trim().orEmpty()
        if (cleanTitle.isBlank()) return emptyList()

        val wantsSteelbook = STEELBOOK_WANT_REGEX.containsMatchIn(edition.orEmpty())
        val query = buildString {
            append(cleanTitle)
            append(' ')
            append(formatHint(format))
            if (wantsSteelbook) append(" Steelbook")
        }

        fun extractKeyword(resp: EbaySearchResponse): List<Double> = filterAndExtractListingTotals(
            summaries = resp.itemSummaries,
            marketplace = marketplace,
            title = cleanTitle,
            format = format,
            edition = edition,
            isTvOrBoxSet = isTvOrBoxSet,
            applyTitleFilter = true,
        )

        val domesticBuyNow = domesticFilter(FILTER_USED_BUY_NOW, marketplace)
        val domesticAll = domesticFilter(FILTER_USED_ALL, marketplace)

        var best = extractKeyword(search(null, query, "617", domesticBuyNow, SORT_PRICE_ASC))
        if (best.size < 3) {
            val allDomesticInCat = extractKeyword(search(null, query, "617", domesticAll, SORT_PRICE_ASC))
            if (allDomesticInCat.size > best.size) best = allDomesticInCat
        }
        if (best.isEmpty()) {
            best = extractKeyword(search(null, query, null, domesticAll, SORT_PRICE_ASC))
        }
        if (best.isEmpty()) {
            best = extractKeyword(search(null, query, "617", FILTER_USED_ALL, SORT_PRICE_ASC))
        }
        return best
    }
}

@Singleton
class PricingRepository @Inject constructor(
    private val ebayAuth: EbayAuthApi,
    private val ebayBrowse: EbayBrowseApi,
    private val priceDao: PriceHistoryDao,
    private val collectionDao: CollectionDao,
    private val titleDao: TitleDao,
    private val settings: SettingsRepository,
    private val syncScheduler: SyncScheduler,
) {
    private val tokenMutex = Mutex()
    private var cachedToken: String? = null
    private var cachedTokenExpiresAt: Long = 0L
    private var cachedCredHash: String = ""

    fun observeForItem(itemId: String): Flow<List<PricePointEntity>> = priceDao.observeForItem(itemId)
    fun observeAll(): Flow<List<PricePointEntity>> = priceDao.observeAll()

    suspend fun testConnection(): Result<Boolean> = try {
        getAccessToken(forceRefresh = true)
        Result.success(settings.current().isEbaySandbox)
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        Result.failure(toReadableHttpError(e))
    } catch (e: Exception) {
        Result.failure(e)
    }

    private fun baseUrl(isSandbox: Boolean): String =
        if (isSandbox) EbayAuthApi.SANDBOX_BASE_URL else EbayAuthApi.BASE_URL

    private fun toReadableHttpError(e: HttpException): IllegalStateException {
        val rawBody = runCatching { e.response()?.errorBody()?.string() }.getOrNull()
        return IllegalStateException(EbayPricingHelpers.formatHttpError(e.code(), rawBody), e)
    }

    private fun hashCredentials(clientId: String, clientSecret: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$clientId:$clientSecret".toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(digest)
    }

    private suspend fun getAccessToken(forceRefresh: Boolean = false): String = tokenMutex.withLock {
        val prefs = settings.current()
        if (!prefs.hasEbayKeys) {
            cachedToken = null
            cachedTokenExpiresAt = 0L
            cachedCredHash = ""
            throw MissingEbayKeysException()
        }

        val credHash = hashCredentials(prefs.ebayClientId, prefs.ebayClientSecret)
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedToken != null && cachedCredHash == credHash && now < cachedTokenExpiresAt - 120_000L) {
            return cachedToken!!
        }

        val credPair = "${prefs.ebayClientId}:${prefs.ebayClientSecret}"
        val basic = "Basic " + Base64.getEncoder().encodeToString(credPair.toByteArray(Charsets.UTF_8))
        val resp = try {
            ebayAuth.token(
                url = "${baseUrl(prefs.isEbaySandbox)}identity/v1/oauth2/token",
                basicAuth = basic,
            )
        } catch (e: HttpException) {
            throw toReadableHttpError(e)
        }
        cachedToken = resp.accessToken
        cachedTokenExpiresAt = now + (resp.expiresIn * 1000L)
        cachedCredHash = credHash
        resp.accessToken
    }

    /**
     * Queries eBay Browse API for second-hand listings, preferring exact domestic barcode (GTIN)
     * hits and falling back through domestic then international filtered keyword searches sorted
     * by lowest price.
     */
    suspend fun estimateBarcodeOrTitle(
        barcode: String?,
        title: String?,
        format: DiscFormat?,
        @Suppress("UNUSED_PARAMETER") year: Int? = null,
        edition: String? = null,
        isTvOrBoxSet: Boolean = false,
    ): Result<PriceEstimate?> = try {
        val prefs = settings.current()
        if (!prefs.hasEbayKeys) throw MissingEbayKeysException()

        val marketplace = prefs.ebayMarketplace
        val searchUrl = "${baseUrl(prefs.isEbaySandbox)}buy/browse/v1/item_summary/search"
        val token = getAccessToken()
        val bearer = "Bearer $token"

        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = barcode,
            title = title,
            format = format,
            marketplace = marketplace,
            edition = edition,
            isTvOrBoxSet = isTvOrBoxSet,
        ) { gtin, query, categoryIds, filter, sort ->
            ebayBrowse.search(
                url = searchUrl,
                bearer = bearer,
                marketplaceId = marketplace.id,
                gtin = gtin,
                query = query,
                categoryIds = categoryIds,
                filter = filter,
                sort = sort,
                limit = 50,
            )
        }

        val estimate = PriceAnalytics.estimateFromPrices(prices, marketplace.currencyCode)
        if (estimate == null && prefs.isEbaySandbox) {
            Result.failure(EbaySandboxNoListingsException())
        } else {
            Result.success(estimate)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        Result.failure(toReadableHttpError(e))
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun refreshItemPrice(item: CollectionItemEntity, title: TitleEntity?): Result<PricePointEntity?> {
        val estimateResult = estimateBarcodeOrTitle(
            barcode = item.barcode,
            title = title?.title,
            format = item.format,
            year = title?.year,
            edition = item.edition,
            isTvOrBoxSet = title?.mediaType == MediaType.TV || item.completeSeries,
        )
        val estimate = estimateResult.getOrElse { return Result.failure(it) } ?: return Result.success(null)

        val now = System.currentTimeMillis()
        val dayKey = PriceAnalytics.dayKeyFor(now)
        val point = PricePointEntity(
            id = "${item.id}:$dayKey",
            itemId = item.id,
            dayKey = dayKey,
            recordedAt = now,
            medianPrice = estimate.median,
            lowPrice = estimate.low,
            highPrice = estimate.high,
            sampleCount = estimate.sampleCount,
            currency = estimate.currency,
            source = "EBAY_USED",
        )
        priceDao.upsert(point)
        syncScheduler.onLocalChange()
        return Result.success(point)
    }

    suspend fun recordManualValuation(itemId: String, amount: Double, currency: String): PricePointEntity {
        val now = System.currentTimeMillis()
        val dayKey = PriceAnalytics.dayKeyFor(now)
        val point = PricePointEntity(
            id = "$itemId:$dayKey",
            itemId = itemId,
            dayKey = dayKey,
            recordedAt = now,
            medianPrice = amount,
            lowPrice = amount,
            highPrice = amount,
            sampleCount = 1,
            currency = currency,
            source = "MANUAL",
        )
        priceDao.upsert(point)
        syncScheduler.onLocalChange()
        return point
    }

    suspend fun refreshAllOwned(
        skipIfUpdatedToday: Boolean = false,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): RefreshAllResult {
        val prefs = settings.current()
        if (!prefs.hasEbayKeys) throw MissingEbayKeysException()

        val owned = collectionDao.byStatus(ItemStatus.OWNED)
        val today = PriceAnalytics.dayKeyFor(System.currentTimeMillis())
        val titlesByKey = titleDao.all().associateBy { it.key }

        var updated = 0
        var noListings = 0
        var failed = 0
        var lastError: String? = null

        for ((index, item) in owned.withIndex()) {
            onProgress(index, owned.size)
            val existingLatest = if (skipIfUpdatedToday) priceDao.latestForItem(item.id) else null
            if (skipIfUpdatedToday && existingLatest?.dayKey == today) {
                continue
            }

            val res = refreshItemPrice(item, titlesByKey[item.titleKey])
            val failure = res.exceptionOrNull()
            if (failure is EbaySandboxNoListingsException) {
                onProgress(owned.size, owned.size)
                return RefreshAllResult(
                    total = owned.size,
                    updated = updated,
                    noListings = owned.size - updated,
                    failed = 0,
                    lastError = failure.message,
                )
            }
            res.onSuccess { point ->
                if (point != null) updated++ else noListings++
            }.onFailure { e ->
                failed++
                if (lastError == null) lastError = e.message
            }
            if (index < owned.lastIndex) delay(200L)
        }
        onProgress(owned.size, owned.size)
        return RefreshAllResult(
            total = owned.size,
            updated = updated,
            noListings = noListings,
            failed = failed,
            lastError = lastError,
        )
    }
}
