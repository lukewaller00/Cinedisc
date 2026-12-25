package com.cinedisc.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import com.cinedisc.app.domain.PriceTrend
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.LocalCinediscColors
import com.cinedisc.app.ui.theme.tabular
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
    val semantic = LocalCinediscColors.current
    val positive = trend.absoluteChange >= 0.0
    val isNeutral = abs(trend.absoluteChange) < 0.005
    val (bg, fg) = when {
        isNeutral -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
        positive -> semantic.positiveContainer to semantic.onPositiveContainer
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

    Surface(color = bg, contentColor = fg, shape = MaterialTheme.shapes.small, modifier = modifier) {
        Text(
            text = "$prefix$sign${Fmt.money(abs(trend.absoluteChange), currencySymbol)}$pctText",
            style = MaterialTheme.typography.labelSmall.tabular(),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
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
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            shape = MaterialTheme.shapes.medium,
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                "No price snapshots recorded yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(CinediscSpacing.lg),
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
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    val guideColor = MaterialTheme.colorScheme.outlineVariant
    val refColor = MaterialTheme.colorScheme.tertiary
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow

    fun indexForX(x: Float, totalWidth: Int, padPx: Float): Int {
        if (points.size <= 1) return 0
        val usable = (totalWidth - padPx * 2f).coerceAtLeast(1f)
        val ratio = ((x - padPx) / usable).coerceIn(0f, 1f)
        return (ratio * (points.size - 1) + 0.5f).toInt().coerceIn(0, points.lastIndex)
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
        // Selected point readout header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    formatDayKeyLong(selected.dayKey),
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                ) {
                    Text(
                        Fmt.money(selected.value, currencySymbol),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        fontWeight = FontWeight.Bold,
                    )
                    selected.subtitle?.let { sub ->
                        Text(
                            sub,
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (referenceLabel != null && referencePrice != null && referencePrice > 0.0) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f),
                    shape = MaterialTheme.shapes.small,
                ) {
                    Text(
                        referenceLabel,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
                    )
                }
            }
        }

        // Chart canvas + Y axis labels (160dp height, 56dp Y-axis, tap + drag scrub)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .width(56.dp)
                    .fillMaxHeight()
                    .padding(vertical = CinediscSpacing.xs),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                Text(
                    Fmt.money(maxVal, currencySymbol),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    Fmt.money(midVal, currencySymbol),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    Fmt.money(minVal, currencySymbol),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(CinediscSpacing.sm))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(points) {
                            val padPx = CinediscSpacing.md.toPx()
                            detectTapGestures { offset ->
                                selectedIdx = indexForX(offset.x, size.width, padPx)
                            }
                        }
                        .pointerInput(points) {
                            val padPx = CinediscSpacing.md.toPx()
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                selectedIdx = indexForX(change.position.x, size.width, padPx)
                            }
                        },
                ) {
                    val pad = CinediscSpacing.md.toPx()
                    val w = size.width
                    val h = size.height
                    val plotW = (w - pad * 2f).coerceAtLeast(1f)
                    val plotH = (h - pad * 2f).coerceAtLeast(1f)
                    val range = (maxVal - minVal).coerceAtLeast(0.01)

                    fun yFor(v: Double): Float =
                        pad + plotH * (1f - ((v - minVal) / range).toFloat())

                    // Horizontal gridlines (top, mid, bottom)
                    listOf(pad, pad + plotH / 2f, pad + plotH).forEach { gy ->
                        drawLine(
                            color = gridColor,
                            start = Offset(pad, gy),
                            end = Offset(w - pad, gy),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    // Optional dashed reference line (e.g. purchase price / total spend)
                    if (referencePrice != null && referencePrice > 0.0) {
                        val refY = yFor(referencePrice)
                        drawLine(
                            color = refColor,
                            start = Offset(pad, refY),
                            end = Offset(w - pad, refY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
                        )
                    }

                    val coords = points.mapIndexed { idx, p ->
                        val x = if (points.size == 1) pad + plotW / 2f else pad + plotW * (idx.toFloat() / (points.size - 1))
                        Offset(x, yFor(p.value))
                    }

                    // Vertical crosshair guide line at selected point
                    if (coords.isNotEmpty() && coords.size >= 2) {
                        val selX = coords[safeIdx].x
                        drawLine(
                            color = guideColor,
                            start = Offset(selX, pad),
                            end = Offset(selX, pad + plotH),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f),
                        )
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
                            lineTo(coords.last().x, pad + plotH)
                            lineTo(coords.first().x, pad + plotH)
                            close()
                        }
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent),
                                startY = pad,
                                endY = pad + plotH,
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
                            drawCircle(color = lineColor.copy(alpha = 0.24f), radius = 10.dp.toPx(), center = pt)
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

        // X-axis date labels (64dp start aligns with 56dp Y-axis + 8dp gap)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 64.dp, end = CinediscSpacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (points.size == 1) {
                Text(
                    "Initial snapshot — refresh over time to track price changes",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(formatDayKeyShort(points.first().dayKey), style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (points.size >= 3) {
                    Text(formatDayKeyShort(points[points.size / 2].dayKey), style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(formatDayKeyShort(points.last().dayKey), style = MaterialTheme.typography.labelSmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
