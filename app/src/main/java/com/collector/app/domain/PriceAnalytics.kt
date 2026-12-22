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

    private fun percentile(sorted: List<Double>, p: Double): Double {
        val idx = p * (sorted.size - 1)
        val lo = idx.toInt().coerceIn(0, sorted.lastIndex)
        val hi = (lo + 1).coerceAtMost(sorted.lastIndex)
        val frac = idx - lo
        return sorted[lo] + (sorted[hi] - sorted[lo]) * frac
    }

    private fun medianOf(sorted: List<Double>): Double {
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }

    /**
     * Computes a realistic second-hand market estimate from active listing totals.
     *
     * Active Buy-It-Now listings exhibit strong right-skew (survivorship bias): cheap copies sell
     * quickly while overpriced placeholder asks linger. We therefore:
     * 1. Strip extreme low junk outliers far below Q1 without discarding genuine cheapest copies.
     * 2. Trim the upper 15% tail when at least 6 listings remain.
     * 3. Apply a Tukey upper fence paired with a competitive-floor cap (`max(Q1 * 1.75, Q1 + 2.0)`)
     *    when at least 5 listings remain, then take the median of the surviving cluster.
     */
    fun estimateFromPrices(prices: List<Double>, currency: String): PriceEstimate? {
        val valid = prices.filter { it.isFinite() && it > 0.0 }.sorted()
        if (valid.isEmpty()) return null

        val competitive = if (valid.size <= 3) {
            valid
        } else {
            // Step A: strip rogue low junk listings far below the lower quartile.
            val rawQ1 = percentile(valid, 0.25)
            val floorCleaned = valid.filter { it >= rawQ1 * 0.45 }.takeIf { it.size >= 3 } ?: valid

            // Step B: trim extreme upper tail on larger samples to counter active-listing bloat.
            val topTrimmed = if (floorCleaned.size >= 6) {
                val highCut = maxOf(1, (floorCleaned.size * 0.15).toInt())
                floorCleaned.subList(0, floorCleaned.size - highCut)
            } else {
                floorCleaned
            }

            // Step C: Tukey upper fence + competitive-floor cap.
            val q1 = percentile(topTrimmed, 0.25)
            val q3 = percentile(topTrimmed, 0.75)
            val iqr = (q3 - q1).coerceAtLeast(0.0)
            val tukeyUpper = q3 + 1.5 * iqr
            val upperBound = if (topTrimmed.size >= 5) {
                val floorCap = maxOf(q1 * 1.75, q1 + 2.0)
                minOf(tukeyUpper, floorCap)
            } else {
                tukeyUpper
            }
            topTrimmed.filter { it <= upperBound }.takeIf { it.size >= 2 } ?: topTrimmed
        }

        return PriceEstimate(
            median = medianOf(competitive),
            low = competitive.first(),
            high = competitive.last(),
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
