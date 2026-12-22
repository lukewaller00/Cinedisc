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
        val sort: String?,
    )

    private fun summary(
        price: String,
        currency: String = "GBP",
        shipping: String? = null,
        shipCurrency: String = currency,
        title: String? = null,
    ) = EbayItemSummary(
        title = title,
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
    fun searchUsedPrices_stopsAtGtinWhenTwoOrMoreDomesticResults() = runBlocking {
        val calls = mutableListOf<SearchCall>()
        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = "5050582972832",
            title = "The Wolf of Wall Street",
            format = DiscFormat.BLU_RAY,
            marketplace = EbayMarketplace.UK,
        ) { gtin, query, categoryIds, filter, sort ->
            calls += SearchCall(gtin, query, categoryIds, filter, sort)
            EbaySearchResponse(
                total = 3,
                itemSummaries = listOf(summary("4.00"), summary("5.00"), summary("6.00")),
            )
        }

        assertEquals(listOf(4.0, 5.0, 6.0), prices)
        assertEquals(1, calls.size)
        assertEquals("5050582972832", calls.single().gtin)
        assertEquals(EbayPricingHelpers.domesticFilter(EbayPricingHelpers.FILTER_USED_BUY_NOW, EbayMarketplace.UK), calls.single().filter)
        assertEquals(EbayPricingHelpers.SORT_PRICE_ASC, calls.single().sort)
    }

    @Test
    fun searchUsedPrices_preservesExactGtinMatchesEvenWhenFewerThanThree() = runBlocking {
        val calls = mutableListOf<SearchCall>()
        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = "5050582972832",
            title = "Hot Fuzz",
            format = DiscFormat.BLU_RAY,
            marketplace = EbayMarketplace.UK,
        ) { gtin, query, categoryIds, filter, sort ->
            calls += SearchCall(gtin, query, categoryIds, filter, sort)
            when {
                gtin != null && filter == EbayPricingHelpers.domesticFilter(EbayPricingHelpers.FILTER_USED_BUY_NOW, EbayMarketplace.UK) ->
                    EbaySearchResponse(total = 1, itemSummaries = listOf(summary("4.50", title = "Hot Fuzz Blu-ray")))
                gtin != null && filter == EbayPricingHelpers.domesticFilter(EbayPricingHelpers.FILTER_USED_ALL, EbayMarketplace.UK) ->
                    EbaySearchResponse(
                        total = 2,
                        itemSummaries = listOf(
                            summary("4.50", title = "Hot Fuzz Blu-ray"),
                            summary("5.20", title = "Hot Fuzz Blu-ray"),
                        ),
                    )
                else -> error("Keyword fallback should not run when exact GTIN matches exist")
            }
        }

        assertEquals(listOf(4.50, 5.20), prices)
        assertTrue(calls.all { it.gtin != null })
    }

    @Test
    fun searchUsedPrices_recoversFromGtinHttp400AndFallsBackToKeyword() = runBlocking {
        val calls = mutableListOf<SearchCall>()
        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = "5050582972832",
            title = "The Wolf of Wall Street",
            format = DiscFormat.BLU_RAY,
            marketplace = EbayMarketplace.UK,
        ) { gtin, query, categoryIds, filter, sort ->
            calls += SearchCall(gtin, query, categoryIds, filter, sort)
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
        assertEquals(EbayPricingHelpers.domesticFilter(EbayPricingHelpers.FILTER_USED_BUY_NOW, EbayMarketplace.UK), calls.last().filter)
        assertEquals(EbayPricingHelpers.SORT_PRICE_ASC, calls.last().sort)
    }

    @Test
    fun searchUsedPrices_fallsBackToInternationalOnlyWhenDomesticEmpty() = runBlocking {
        val calls = mutableListOf<SearchCall>()
        val prices = EbayPricingHelpers.searchUsedPrices(
            barcode = null,
            title = "Heat",
            format = DiscFormat.UHD_4K,
            marketplace = EbayMarketplace.UK,
        ) { gtin, query, categoryIds, filter, sort ->
            calls += SearchCall(gtin, query, categoryIds, filter, sort)
            if (categoryIds == "617" && filter == EbayPricingHelpers.FILTER_USED_ALL) {
                EbaySearchResponse(
                    total = 2,
                    itemSummaries = listOf(
                        summary("11.00", title = "Heat 4K UHD Blu-ray"),
                        summary("13.00", title = "Heat 4K UHD"),
                    ),
                )
            } else {
                EbaySearchResponse(total = 0, itemSummaries = emptyList())
            }
        }

        val domesticBuyNow = EbayPricingHelpers.domesticFilter(EbayPricingHelpers.FILTER_USED_BUY_NOW, EbayMarketplace.UK)
        val domesticAll = EbayPricingHelpers.domesticFilter(EbayPricingHelpers.FILTER_USED_ALL, EbayMarketplace.UK)
        assertEquals(listOf(11.0, 13.0), prices)
        assertEquals(4, calls.size)
        assertEquals(SearchCall(null, "Heat 4K UHD", "617", domesticBuyNow, EbayPricingHelpers.SORT_PRICE_ASC), calls[0])
        assertEquals(SearchCall(null, "Heat 4K UHD", "617", domesticAll, EbayPricingHelpers.SORT_PRICE_ASC), calls[1])
        assertEquals(SearchCall(null, "Heat 4K UHD", null, domesticAll, EbayPricingHelpers.SORT_PRICE_ASC), calls[2])
        assertEquals(SearchCall(null, "Heat 4K UHD", "617", EbayPricingHelpers.FILTER_USED_ALL, EbayPricingHelpers.SORT_PRICE_ASC), calls[3])
    }

    @Test
    fun filterAndExtractListingTotals_rejectsBundlesSteelbooksWrongFormatAndUnrelatedMovies() {
        val items = listOf(
            summary("2.97", title = "DVD, Blu-Rays And Boxsets Available - Plenty of Choices- All Genres"),
            summary("5.98", title = "Paul (Blu-ray, 2012) From the producers of Hot Fuzz - Simon Pegg"),
            summary("6.97", title = "Universal Hot Fuzz Blu-ray (18) Simon Pegg Nick Frost"),
            summary("8.15", title = "Hot Fuzz Blu-ray 2007"),
            summary("9.24", title = "Hot Fuzz blu ray"),
            summary("14.98", title = "Shaun of the Dead/Hot Fuzz/The World's End Blu-Ray"),
            summary("16.48", title = "Shaun Of The Dead & Hot Fuzz Blu-ray 2 Film Set"),
            summary("28.33", title = "Mixed DVD Bundle Job Lot incl. Hot Fuzz, Logan, Transformers"),
            summary("3.00", title = "Hot Fuzz DVD 2007"),
            summary("70.00", title = "Hot Fuzz (2007) on 4K UHD + Bluray, UK Steelbook"),
            summary("79.99", title = "Hot Fuzz 2007 Limited Edition Steelbook Blu-ray"),
            summary("266.50", title = "Hot Fuzz EverythingBlu Exclusive Blu Ray SteelBook /BluBox"),
            summary("29.04", title = "Shaun Of The Dead, Hot Fuzz, Paul & The World's End Blu-ray collection"),
        )
        val totals = EbayPricingHelpers.filterAndExtractListingTotals(
            summaries = items,
            marketplace = EbayMarketplace.UK,
            title = "Hot Fuzz",
            format = DiscFormat.BLU_RAY,
            edition = null,
            isTvOrBoxSet = false,
            applyTitleFilter = true,
        )
        assertEquals(listOf(6.97, 8.15, 9.24), totals)
    }

    @Test
    fun filterAndExtractListingTotals_keepsSteelbooksWhenEditionIsSteelbook() {
        val items = listOf(
            summary("8.15", title = "Hot Fuzz Blu-ray 2007"),
            summary("33.55", title = "Hot Fuzz Steelbook Play Exclusive Blu-ray OOP"),
            summary("66.48", title = "Hot Fuzz lenti slip steelbook blu ray"),
            summary("79.99", title = "Hot Fuzz 2007 Limited Edition Steelbook Blu-ray"),
        )
        val totals = EbayPricingHelpers.filterAndExtractListingTotals(
            summaries = items,
            marketplace = EbayMarketplace.UK,
            title = "Hot Fuzz",
            format = DiscFormat.BLU_RAY,
            edition = "SteelBook",
            isTvOrBoxSet = false,
            applyTitleFilter = true,
        )
        assertEquals(listOf(33.55, 66.48, 79.99), totals)
    }
}
