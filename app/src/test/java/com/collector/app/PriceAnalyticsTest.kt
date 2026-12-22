package com.collector.app

import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.PricePointEntity
import com.collector.app.domain.PriceAnalytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PriceAnalyticsTest {

    @Test
    fun returnsNullWhenNoValidPrices() {
        assertNull(PriceAnalytics.estimateFromPrices(emptyList(), "GBP"))
        assertNull(PriceAnalytics.estimateFromPrices(listOf(0.0, -5.0, Double.NaN), "GBP"))
    }

    @Test
    fun trimsOutliersAndComputesMedian() {
        // 10 prices: extreme low (0.50) and extreme high (199.00) should be trimmed
        val raw = listOf(0.50, 4.0, 5.0, 6.0, 6.5, 7.0, 7.5, 8.0, 9.0, 199.00)
        val est = PriceAnalytics.estimateFromPrices(raw, "GBP")
        assertNotNull(est)
        est!!
        assertEquals(6.75, est.median, 0.001)
        assertEquals(4.0, est.low, 0.001)
        assertEquals(9.0, est.high, 0.001)
        assertEquals(10, est.sampleCount)
    }

    @Test
    fun computesEvenAndOddMediansWithoutTrimmingForSmallLists() {
        val odd = PriceAnalytics.estimateFromPrices(listOf(10.0, 4.0, 6.0), "GBP")!!
        assertEquals(6.0, odd.median, 0.001)
        assertEquals(4.0, odd.low, 0.001)
        assertEquals(10.0, odd.high, 0.001)

        val even = PriceAnalytics.estimateFromPrices(listOf(4.0, 6.0, 8.0, 10.0), "GBP")!!
        assertEquals(7.0, even.median, 0.001)
    }

    @Test
    fun buildsCollectionHistoryUsingCarryForwardValuation() {
        val items = listOf(
            CollectionItemEntity(id = "a", titleKey = "movie:1", status = ItemStatus.OWNED),
            CollectionItemEntity(id = "b", titleKey = "movie:2", status = ItemStatus.OWNED),
            CollectionItemEntity(id = "deleted", titleKey = "movie:3", status = ItemStatus.OWNED, deleted = true),
        )
        val points = listOf(
            PricePointEntity("a:2026-11-01", "a", "2026-11-01", 1000L, 8.0, 6.0, 10.0, 5, "GBP"),
            PricePointEntity("b:2026-11-01", "b", "2026-11-01", 1000L, 12.0, 10.0, 15.0, 5, "GBP"),
            // Only item "a" refreshed on day 2; item "b" should carry forward £12.00
            PricePointEntity("a:2026-11-08", "a", "2026-11-08", 2000L, 11.0, 9.0, 13.0, 6, "GBP"),
            // Deleted item points should be ignored
            PricePointEntity("deleted:2026-11-08", "deleted", "2026-11-08", 2000L, 50.0, 50.0, 50.0, 1, "GBP"),
        )

        val history = PriceAnalytics.buildCollectionHistory(items, points)

        assertEquals(2, history.size)
        assertEquals("2026-11-01", history[0].dayKey)
        assertEquals(20.0, history[0].totalValue, 0.001)
        assertEquals(2, history[0].pricedCount)

        assertEquals("2026-11-08", history[1].dayKey)
        assertEquals(23.0, history[1].totalValue, 0.001)
        assertEquals(2, history[1].pricedCount)
    }

    @Test
    fun computesPositiveAndNegativeTrend() {
        val up = PriceAnalytics.computeTrend(earliest = 10.0, latest = 12.5)
        assertEquals(2.5, up.absoluteChange, 0.001)
        assertEquals(25.0, up.percentChange!!, 0.001)

        val down = PriceAnalytics.computeTrend(earliest = 20.0, latest = 15.0)
        assertEquals(-5.0, down.absoluteChange, 0.001)
        assertEquals(-25.0, down.percentChange!!, 0.001)
    }

    @Test
    fun activeListingRightSkew_capsMegaSellerPlaceholderPrices() {
        // Mirrors real clean UK Hot Fuzz Blu-ray active listings:
        // cheap genuine copies £6.97–£9.69 alongside lingering £25.99–£85.99 placeholder asks.
        val raw = listOf(6.97, 8.15, 9.24, 9.55, 9.69, 25.99, 32.99, 36.99, 39.99, 85.99)
        val est = PriceAnalytics.estimateFromPrices(raw, "GBP")!!
        assertEquals(9.24, est.median, 0.001)
        assertEquals(6.97, est.low, 0.001)
        assertEquals(9.69, est.high, 0.001)
        assertEquals(10, est.sampleCount)
    }

    @Test
    fun activeListingHeavySkew_estimatesFromCompetitiveFloorCluster() {
        val raw = listOf(5.0, 5.5, 6.0, 25.0, 30.0, 45.0, 80.0)
        val est = PriceAnalytics.estimateFromPrices(raw, "GBP")!!
        assertEquals(5.50, est.median, 0.001)
        assertEquals(5.0, est.low, 0.001)
        assertEquals(6.0, est.high, 0.001)
        assertEquals(7, est.sampleCount)
    }

    @Test
    fun stripsMultipleRogueLowOutliersWithoutDroppingGenuineFloor() {
        val raw = listOf(1.0, 1.5, 25.0, 28.0, 30.0, 32.0, 35.0, 38.0, 40.0, 42.0)
        val est = PriceAnalytics.estimateFromPrices(raw, "GBP")!!
        assertEquals(25.0, est.low, 0.001)
        assertEquals(10, est.sampleCount)
    }
}
