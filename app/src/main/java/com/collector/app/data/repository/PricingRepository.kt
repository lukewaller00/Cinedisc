package com.collector.app.data.repository

import com.collector.app.data.local.CollectionDao
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.DiscFormat
import com.collector.app.data.local.ItemStatus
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
    ): List<Double> = summaries.mapNotNull { item ->
        val price = item.price ?: return@mapNotNull null
        if (!price.currency.equals(marketplace.currencyCode, ignoreCase = true)) return@mapNotNull null
        val base = price.value?.toDoubleOrNull()?.takeIf { it > 0.0 } ?: return@mapNotNull null
        val ship = item.shippingOptions.firstOrNull()?.shippingCost
        val shipVal = if (ship?.currency.equals(marketplace.currencyCode, ignoreCase = true)) {
            ship?.value?.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        } else {
            0.0
        }
        base + shipVal
    }

    suspend fun searchUsedPrices(
        barcode: String?,
        title: String?,
        format: DiscFormat?,
        marketplace: EbayMarketplace,
        search: suspend (gtin: String?, query: String?, categoryIds: String?, filter: String?) -> EbaySearchResponse,
    ): List<Double> {
        val gtinPrices = mutableListOf<Double>()
        val cleanDigits = barcode?.let(BarcodeLookup::normalize)?.filter(Char::isDigit).orEmpty()
        if (cleanDigits.isNotBlank()) {
            val gtinVariants = buildList {
                add(cleanDigits)
                if (cleanDigits.length == 13 && cleanDigits.startsWith('0')) add(cleanDigits.drop(1))
            }
            for (gtin in gtinVariants) {
                val resp = try {
                    search(gtin, null, null, FILTER_USED_BUY_NOW)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: HttpException) {
                    if (e.code() == 400) continue
                    throw e
                }
                gtinPrices += extractListingTotals(resp.itemSummaries, marketplace)
                if (gtinPrices.size >= 3) break
            }
        }

        if (gtinPrices.size >= 3) return gtinPrices

        val cleanTitle = title?.trim().orEmpty()
        var bestKeyword = emptyList<Double>()
        if (cleanTitle.isNotBlank()) {
            val query = "$cleanTitle ${formatHint(format)}"
            bestKeyword = extractListingTotals(
                search(null, query, "617", FILTER_USED_BUY_NOW).itemSummaries,
                marketplace,
            )
            if (bestKeyword.size < 3) {
                val allUsedInCat = extractListingTotals(
                    search(null, query, "617", FILTER_USED_ALL).itemSummaries,
                    marketplace,
                )
                if (allUsedInCat.size > bestKeyword.size) {
                    bestKeyword = allUsedInCat
                }
            }
            if (bestKeyword.isEmpty()) {
                val allUsedBroad = extractListingTotals(
                    search(null, query, null, FILTER_USED_ALL).itemSummaries,
                    marketplace,
                )
                if (allUsedBroad.isNotEmpty()) {
                    bestKeyword = allUsedBroad
                }
            }
        }

        return when {
            bestKeyword.size >= 3 -> bestKeyword
            gtinPrices.size >= bestKeyword.size && gtinPrices.isNotEmpty() -> gtinPrices
            else -> bestKeyword
        }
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
     * Queries eBay Browse API for second-hand listings, preferring exact barcode (GTIN)
     * and falling back through progressively broader keyword searches.
     */
    suspend fun estimateBarcodeOrTitle(
        barcode: String?,
        title: String?,
        format: DiscFormat?,
        @Suppress("UNUSED_PARAMETER") year: Int? = null,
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
        ) { gtin, query, categoryIds, filter ->
            ebayBrowse.search(
                url = searchUrl,
                bearer = bearer,
                marketplaceId = marketplace.id,
                gtin = gtin,
                query = query,
                categoryIds = categoryIds,
                filter = filter,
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
