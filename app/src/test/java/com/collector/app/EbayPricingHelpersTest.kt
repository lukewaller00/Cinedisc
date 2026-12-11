package com.collector.app

import com.collector.app.data.local.DiscFormat
import com.collector.app.data.remote.EbayItemSummary
import com.collector.app.data.remote.EbayMoney
import com.collector.app.data.remote.EbaySearchResponse
import com.collector.app.data.remote.EbayShippingOption
import com.collector.app.data.repository.EbayPricingHelpers
import com.collector.app.data.settings.EbayMarketplace
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class EbayPricingHelpersTest {

    private data class SearchCall(
        val gtin: String?,
        val query: String?,
        val categoryIds: String?,
        val filter: String?,
    )

    private fun summary(price: String, currency: String = "GBP", shipping: String? = null, shipCurrency: String = currency) =
        EbayItemSummary(
            price = EbayMoney(value = price, currency = currency),
            shippingOptions = shipping?.let {
                listOf(EbayShippingOption(shippingCost = EbayMoney(value = it, currency = shipCurrency)))
            }.orEmpty(),
        )

    @Test
    fun formatHttpError_extractsOAuthErrorDescription() {
        val body = """{"error":"invalid_client","error_description":"client authentication failed"}"""
        val msg = EbayPricingHelpers.formatHttpError(401, body)
        assertEquals("eBay API error (401): client authentication failed", msg)
    }

    @Test
    fun formatHttpError_extractsBrowseLongMessage() {
        val body = """{"errors":[{"errorId":12001,"message":"Short msg","longMessage":"Invalid filter field"}]}"""
        val msg = EbayPricingHelpers.formatHttpError(400, body)
        assertEquals("eBay API error (400): Invalid filter field", msg)
    }

    @Test
    fun formatHttpError_fallsBackOnNonJsonOrBlankBody() {
        assertEquals("eBay API error (HTTP 503)", EbayPricingHelpers.formatHttpError(503, ""))
        assertEquals("eBay API error (HTTP 502)", EbayPricingHelpers.formatHttpError(502, "<html>bad gateway</html>"))
    }

    @Test
    fun extractListingTotals_sumsMatchingCurrencyAndIgnoresInvalid() {
        val items = listOf(
            summary("5.00", "GBP", shipping = "1.50"),
            summary("8.00", "GBP", shipping = "2.00", shipCurrency = "USD"), // mismatched ship currency ignored
            summary("10.00", "USD", shipping = "1.00"), // wrong marketplace currency skipped
            summary("0.00", "GBP"), // zero skipped
        )
        val totals = EbayPricingHelpers.extractListingTotals(items, EbayMarketplace.UK)
        assertEquals(listOf(6.50, 8.00), totals)
    }

    @Test
    fun searchUsedPrices_stopsAtGtinWhenThreeOrMoreResults() = runBlocking {
        val calls = mutableListOf<SearchCall>()
        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = "5050582972832",
            title = "The Wolf of Wall Street",
            format = DiscFormat.BLU_RAY,
            marketplace = EbayMarketplace.UK,
        ) { gtin, query, categoryIds, filter ->
            calls += SearchCall(gtin, query, categoryIds, filter)
            EbaySearchResponse(
                total = 3,
                itemSummaries = listOf(summary("4.00"), summary("5.00"), summary("6.00")),
            )
        }

        assertEquals(listOf(4.0, 5.0, 6.0), prices)
        assertEquals(1, calls.size)
        assertEquals("5050582972832", calls.single().gtin)
        assertEquals(EbayPricingHelpers.FILTER_USED_BUY_NOW, calls.single().filter)
    }

    @Test
    fun searchUsedPrices_recoversFromGtinHttp400AndFallsBackToKeyword() = runBlocking {
        val calls = mutableListOf<SearchCall>()
        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = "5050582972832",
            title = "The Wolf of Wall Street",
            format = DiscFormat.BLU_RAY,
            marketplace = EbayMarketplace.UK,
        ) { gtin, query, categoryIds, filter ->
            calls += SearchCall(gtin, query, categoryIds, filter)
            if (gtin != null) {
                throw HttpException(
                    Response.error<EbaySearchResponse>(
                        400,
                        """{"errors":[{"longMessage":"Invalid gtin"}]}""".toResponseBody("application/json".toMediaType()),
                    ),
                )
            }
            EbaySearchResponse(
                total = 3,
                itemSummaries = listOf(summary("3.99"), summary("4.50"), summary("5.00")),
            )
        }

        assertEquals(listOf(3.99, 4.50, 5.00), prices)
        assertTrue(calls.any { it.gtin == "5050582972832" })
        assertEquals("The Wolf of Wall Street Blu-ray", calls.last().query)
        assertEquals("617", calls.last().categoryIds)
        assertEquals(EbayPricingHelpers.FILTER_USED_BUY_NOW, calls.last().filter)
    }

    @Test
    fun searchUsedPrices_escalatesFiltersAndCategoryWhenEarlierPassesEmpty() = runBlocking {
        val calls = mutableListOf<SearchCall>()
        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = null,
            title = "Heat",
            format = DiscFormat.UHD_4K,
            marketplace = EbayMarketplace.UK,
        ) { gtin, query, categoryIds, filter ->
            calls += SearchCall(gtin, query, categoryIds, filter)
            if (categoryIds == null && filter == EbayPricingHelpers.FILTER_USED_ALL) {
                EbaySearchResponse(
                    total = 2,
                    itemSummaries = listOf(summary("11.00"), summary("13.00")),
                )
            } else {
                EbaySearchResponse(total = 0, itemSummaries = emptyList())
            }
        }

        assertEquals(listOf(11.0, 13.0), prices)
        assertEquals(3, calls.size)
        assertEquals(SearchCall(null, "Heat 4K UHD", "617", EbayPricingHelpers.FILTER_USED_BUY_NOW), calls[0])
        assertEquals(SearchCall(null, "Heat 4K UHD", "617", EbayPricingHelpers.FILTER_USED_ALL), calls[1])
        assertEquals(SearchCall(null, "Heat 4K UHD", null, EbayPricingHelpers.FILTER_USED_ALL), calls[2])
    }
}
