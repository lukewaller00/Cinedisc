package com.collector.app.domain

import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.PricePointEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

data class PriceEstimate(
    val median: Double,
    val low: Double,
    val high: Double,
    val sampleCount: Int,
    val currency: String,
)

data class PriceTrend(
    val absoluteChange: Double,
    val percentChange: Double?,
)

data class CollectionValuePoint(
    val dayKey: String,
    val recordedAt: Long,
    val totalValue: Double,
    val pricedCount: Int,
)

object PriceAnalytics {

    fun dayKeyFor(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(ZoneOffset.UTC).format(DateTimeFormatter.ISO_LOCAL_DATE)

    fun epochMsForDay(dayKey: String): Long = runCatching {
        LocalDate.parse(dayKey, DateTimeFormatter.ISO_LOCAL_DATE)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    }.getOrDefault(0L)

    /**
     * Computes a robust market estimate from raw listing totals, trimming extreme top/bottom
     * 10% outliers when at least 5 listings are available.
     */
    fun estimateFromPrices(prices: List<Double>, currency: String): PriceEstimate? {
        val valid = prices.filter { it.isFinite() && it > 0.0 }.sorted()
        if (valid.isEmpty()) return null

        val trimmed = if (valid.size >= 5) {
            val cut = (valid.size * 0.1).toInt().coerceAtLeast(1)
            valid.subList(cut, valid.size - cut)
        } else {
            valid
        }

        val mid = trimmed.size / 2
        val median = if (trimmed.size % 2 == 1) {
            trimmed[mid]
        } else {
            (trimmed[mid - 1] + trimmed[mid]) / 2.0
        }

        return PriceEstimate(
            median = median,
            low = trimmed.first(),
            high = trimmed.last(),
            sampleCount = valid.size,
            currency = currency,
        )
    }

    fun computeTrend(earliest: Double, latest: Double): PriceTrend {
        val delta = latest - earliest
        val pct = if (earliest > 0.0) (delta / earliest) * 100.0 else null
        return PriceTrend(absoluteChange = delta, percentChange = pct)
    }

    /**
     * Builds the whole-collection value timeline using carry-forward valuation:
     * on each recorded day, each owned item contributes its latest known valuation on or before that day.
     */
    fun buildCollectionHistory(
        ownedItems: List<CollectionItemEntity>,
        allPoints: List<PricePointEntity>,
    ): List<CollectionValuePoint> {
        val ownedIds = ownedItems.asSequence().filter { !it.deleted }.map { it.id }.toSet()
        if (ownedIds.isEmpty()) return emptyList()

        val relevant = allPoints
            .filter { it.itemId in ownedIds }
            .sortedWith(compareBy<PricePointEntity> { it.dayKey }.thenBy { it.recordedAt })
        if (relevant.isEmpty()) return emptyList()

        val days = relevant.map { it.dayKey }.distinct().sorted()
        val pointsByDay = relevant.groupBy { it.dayKey }
        val latestByItem = mutableMapOf<String, PricePointEntity>()

        return days.map { day ->
            val dayPoints = pointsByDay[day].orEmpty()
            dayPoints.forEach { p -> latestByItem[p.itemId] = p }
            val total = latestByItem.values.sumOf { it.medianPrice }
            val ts = dayPoints.maxOfOrNull { it.recordedAt } ?: epochMsForDay(day)
            CollectionValuePoint(
                dayKey = day,
                recordedAt = ts,
                totalValue = total,
                pricedCount = latestByItem.size,
            )
        }
    }
}
