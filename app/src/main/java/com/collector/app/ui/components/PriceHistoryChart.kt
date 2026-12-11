package com.collector.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.collector.app.domain.PriceTrend
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

data class PriceChartPoint(
    val dayKey: String,
    val value: Double,
    val subtitle: String? = null,
)

private val shortDateFmt = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
private val longDateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

fun formatDayKeyShort(dayKey: String): String = runCatching {
    LocalDate.parse(dayKey, DateTimeFormatter.ISO_LOCAL_DATE).format(shortDateFmt)
}.getOrDefault(dayKey)

fun formatDayKeyLong(dayKey: String): String = runCatching {
    LocalDate.parse(dayKey, DateTimeFormatter.ISO_LOCAL_DATE).format(longDateFmt)
}.getOrDefault(dayKey)

@Composable
fun PriceTrendBadge(
    trend: PriceTrend,
    currencySymbol: String,
    prefix: String = "",
    modifier: Modifier = Modifier,
) {
    val positive = trend.absoluteChange >= 0.0
    val isNeutral = abs(trend.absoluteChange) < 0.005
    val (bg, fg) = when {
        isNeutral -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        positive -> Color(0xFF1B5E20).copy(alpha = 0.14f) to Color(0xFF2E7D32)
        else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
    }
    val sign = when {
        isNeutral -> ""
        positive -> "+"
        else -> "-"
    }
    val pctText = trend.percentChange?.let { p ->
        val pSign = if (p >= 0 && !isNeutral) "+" else ""
        " ($pSign${"%.1f".format(p)}%)"
    }.orEmpty()

    Surface(color = bg, contentColor = fg, shape = RoundedCornerShape(8.dp), modifier = modifier) {
        Text(
            text = "$prefix$sign${Fmt.money(abs(trend.absoluteChange), currencySymbol)}$pctText",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun PriceHistoryChart(
    points: List<PriceChartPoint>,
    currencySymbol: String,
    modifier: Modifier = Modifier,
    referencePrice: Double? = null,
    referenceLabel: String? = null,
) {
    if (points.isEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp),
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                "No price snapshots recorded yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
        return
    }

    var selectedIdx by remember(points.size) { mutableIntStateOf(points.lastIndex) }
    val safeIdx = selectedIdx.coerceIn(0, points.lastIndex)
    val selected = points[safeIdx]

    val valuesWithRef = remember(points, referencePrice) {
        buildList {
            addAll(points.map { it.value })
            if (referencePrice != null && referencePrice > 0.0) add(referencePrice)
        }
    }
    val rawMin = valuesWithRef.min()
    val rawMax = valuesWithRef.max()
    val span = (rawMax - rawMin).let { if (it < 0.01) 2.0 else it }
    val minVal = (rawMin - span * 0.14).coerceAtLeast(0.0)
    val maxVal = rawMax + span * 0.14
    val midVal = (minVal + maxVal) / 2.0

    val lineColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    val refColor = MaterialTheme.colorScheme.tertiary
    val surfaceColor = MaterialTheme.colorScheme.surface

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Selected point readout header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    formatDayKeyLong(selected.dayKey),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        Fmt.money(selected.value, currencySymbol),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    selected.subtitle?.let { sub ->
                        Text(
                            sub,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (referenceLabel != null && referencePrice != null && referencePrice > 0.0) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        referenceLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        // Chart canvas + Y axis labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(54.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(Fmt.money(maxVal, currencySymbol), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Fmt.money(midVal, currencySymbol), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Fmt.money(minVal, currencySymbol), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(points) {
                            detectTapGestures { offset ->
                                if (points.size <= 1) {
                                    selectedIdx = 0
                                } else {
                                    val pad = 12f
                                    val usable = (size.width - pad * 2f).coerceAtLeast(1f)
                                    val ratio = ((offset.x - pad) / usable).coerceIn(0f, 1f)
                                    selectedIdx = (ratio * (points.size - 1) + 0.5f).toInt().coerceIn(0, points.lastIndex)
                                }
                            }
                        },
                ) {
                    val leftPad = 10.dp.toPx()
                    val rightPad = 10.dp.toPx()
                    val topPad = 10.dp.toPx()
                    val bottomPad = 10.dp.toPx()
                    val w = size.width
                    val h = size.height
                    val plotW = (w - leftPad - rightPad).coerceAtLeast(1f)
                    val plotH = (h - topPad - bottomPad).coerceAtLeast(1f)
                    val range = (maxVal - minVal).coerceAtLeast(0.01)

                    fun yFor(v: Double): Float =
                        topPad + plotH * (1f - ((v - minVal) / range).toFloat())

                    // Horizontal gridlines (top, mid, bottom)
                    listOf(topPad, topPad + plotH / 2f, topPad + plotH).forEach { gy ->
                        drawLine(
                            color = gridColor,
                            start = Offset(leftPad, gy),
                            end = Offset(w - rightPad, gy),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    // Optional dashed reference line (e.g. purchase price / total spend)
                    if (referencePrice != null && referencePrice > 0.0) {
                        val refY = yFor(referencePrice)
                        drawLine(
                            color = refColor,
                            start = Offset(leftPad, refY),
                            end = Offset(w - rightPad, refY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        )
                    }

                    val coords = points.mapIndexed { idx, p ->
                        val x = if (points.size == 1) leftPad + plotW / 2f else leftPad + plotW * (idx.toFloat() / (points.size - 1))
                        Offset(x, yFor(p.value))
                    }

                    if (coords.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(coords.first().x, coords.first().y)
                            for (i in 1 until coords.size) {
                                lineTo(coords[i].x, coords[i].y)
                            }
                        }
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(coords.last().x, topPad + plotH)
                            lineTo(coords.first().x, topPad + plotH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                                startY = topPad,
                                endY = topPad + plotH,
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }

                    // Data point markers
                    coords.forEachIndexed { idx, pt ->
                        val isSel = idx == safeIdx
                        if (isSel) {
                            drawCircle(color = lineColor.copy(alpha = 0.22f), radius = 9.dp.toPx(), center = pt)
                        }
                        drawCircle(color = surfaceColor, radius = if (isSel) 5.dp.toPx() else 3.5.dp.toPx(), center = pt)
                        drawCircle(
                            color = lineColor,
                            radius = if (isSel) 5.dp.toPx() else 3.5.dp.toPx(),
                            center = pt,
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
            }
        }

        // X-axis date labels
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 62.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (points.size == 1) {
                Text(
                    "Initial snapshot — refresh over time to track price changes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(formatDayKeyShort(points.first().dayKey), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (points.size >= 3) {
                    Text(formatDayKeyShort(points[points.size / 2].dayKey), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(formatDayKeyShort(points.last().dayKey), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
