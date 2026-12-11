package com.collector.app.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import com.collector.app.data.local.DiscFormat
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.MediaType
import com.collector.app.data.repository.CollectionRepository
import com.collector.app.data.repository.PricingRepository
import com.collector.app.data.settings.EbayMarketplace
import com.collector.app.data.settings.SettingsRepository
import com.collector.app.domain.CollectionValuePoint
import com.collector.app.domain.PriceAnalytics
import com.collector.app.domain.PriceTrend
import com.collector.app.ui.components.EmptyState
import com.collector.app.ui.components.Fmt
import com.collector.app.ui.components.FormatBadge
import com.collector.app.ui.components.PosterImage
import com.collector.app.ui.components.PriceChartPoint
import com.collector.app.ui.components.PriceHistoryChart
import com.collector.app.ui.components.PriceTrendBadge
import com.collector.app.ui.navigation.Routes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ValuedTitleEntry(
    val itemId: String,
    val titleKey: String,
    val title: String,
    val mediaType: MediaType,
    val posterPath: String?,
    val format: DiscFormat,
    val edition: String?,
    val estimatedValue: Double,
    val purchasePrice: Double?,
)

data class StatsUiState(
    val loading: Boolean = true,
    val totalOwnedCopies: Int = 0,
    val uniqueOwnedTitles: Int = 0,
    val movieCount: Int = 0,
    val tvCount: Int = 0,
    val wishlistCount: Int = 0,
    val totalSpend: Double = 0.0,
    val totalMovieRuntimeMinutes: Int = 0,
    val estimatedCollectionValue: Double = 0.0,
    val pricedCopiesCount: Int = 0,
    val valuedCopiesPurchaseCost: Double = 0.0,
    val collectionHistory: List<CollectionValuePoint> = emptyList(),
    val collectionTrend: PriceTrend? = null,
    val mostValuable: List<ValuedTitleEntry> = emptyList(),
    val formatBreakdown: List<Pair<DiscFormat, Int>> = emptyList(),
    val topGenres: List<Pair<String, Int>> = emptyList(),
    val topDirectors: List<Pair<String, Int>> = emptyList(),
    val decades: List<Pair<String, Int>> = emptyList(),
    val currency: String = "£",
    val ebayMarketplace: EbayMarketplace = EbayMarketplace.UK,
    val hasEbayKeys: Boolean = false,
    val isEbaySandbox: Boolean = false,
    val refreshProgress: Pair<Int, Int>? = null,
    val refreshMessage: String? = null,
)

@HiltViewModel
class StatsViewModel @Inject constructor(
    collection: CollectionRepository,
    private val pricing: PricingRepository,
    settings: SettingsRepository,
) : ViewModel() {

    private val refreshProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    private val refreshMessage = MutableStateFlow<String?>(null)

    val state: StateFlow<StatsUiState> = combine(
        collection.observeByStatus(ItemStatus.OWNED),
        collection.observeByStatus(ItemStatus.WISHLIST),
        pricing.observeAll(),
        settings.settings,
        combine(refreshProgress, refreshMessage) { p, m -> p to m },
    ) { ownedTitles, wishlistTitles, allPrices, prefs, (progress, message) ->
        val ownedCopies = ownedTitles.flatMap { it.owned }
        val wishlistCopies = wishlistTitles.flatMap { it.wishlist }
        val titleByKey = ownedTitles.associate { it.title.key to it.title }

        val latestByItem = allPrices
            .groupBy { it.itemId }
            .mapValues { (_, list) -> list.maxByOrNull { it.dayKey } }

        val valuedEntries = ownedCopies.mapNotNull { item ->
            val latest = latestByItem[item.id] ?: return@mapNotNull null
            val title = titleByKey[item.titleKey] ?: return@mapNotNull null
            ValuedTitleEntry(
                itemId = item.id,
                titleKey = title.key,
                title = title.title,
                mediaType = title.mediaType,
                posterPath = title.posterPath,
                format = item.format,
                edition = item.edition,
                estimatedValue = latest.medianPrice,
                purchasePrice = item.price,
            )
        }

        val collectionHistory = PriceAnalytics.buildCollectionHistory(ownedCopies, allPrices)
        val collectionTrend = if (collectionHistory.size >= 2) {
            PriceAnalytics.computeTrend(collectionHistory.first().totalValue, collectionHistory.last().totalValue)
        } else {
            null
        }

        val formatCounts = ownedCopies
            .groupingBy { it.format }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        val genreCounts = ownedTitles
            .flatMap { it.title.genreList }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key to it.value }

        val directorCounts = ownedTitles
            .flatMap { twi ->
                twi.title.directors.orEmpty()
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
            }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key to it.value }

        val decadeCounts = ownedTitles
            .mapNotNull { it.title.year }
            .groupingBy { "${(it / 10) * 10}s" }
            .eachCount()
            .entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }

        val runtimeMinutes = ownedTitles
            .filter { it.title.mediaType == MediaType.MOVIE }
            .sumOf { it.title.runtime ?: 0 }

        StatsUiState(
            loading = false,
            totalOwnedCopies = ownedCopies.size,
            uniqueOwnedTitles = ownedTitles.size,
            movieCount = ownedTitles.count { it.title.mediaType == MediaType.MOVIE },
            tvCount = ownedTitles.count { it.title.mediaType == MediaType.TV },
            wishlistCount = wishlistCopies.size,
            totalSpend = ownedCopies.mapNotNull { it.price }.sum(),
            totalMovieRuntimeMinutes = runtimeMinutes,
            estimatedCollectionValue = valuedEntries.sumOf { it.estimatedValue },
            pricedCopiesCount = valuedEntries.size,
            valuedCopiesPurchaseCost = valuedEntries.mapNotNull { it.purchasePrice }.sum(),
            collectionHistory = collectionHistory,
            collectionTrend = collectionTrend,
            mostValuable = valuedEntries.sortedByDescending { it.estimatedValue }.take(6),
            formatBreakdown = formatCounts,
            topGenres = genreCounts,
            topDirectors = directorCounts,
            decades = decadeCounts,
            currency = prefs.currency,
            ebayMarketplace = prefs.ebayMarketplace,
            hasEbayKeys = prefs.hasEbayKeys,
            isEbaySandbox = prefs.isEbaySandbox,
            refreshProgress = progress,
            refreshMessage = message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun refreshAllPrices() {
        if (refreshProgress.value != null) return
        viewModelScope.launch {
            refreshMessage.value = null
            runCatching {
                pricing.refreshAllOwned { done, total ->
                    refreshProgress.value = done to total
                }
            }.onSuccess { res ->
                refreshMessage.value = when {
                    res.total == 0 -> "No owned items to price."
                    res.lastError != null && res.updated == 0 -> res.lastError
                    res.failed == res.total -> res.lastError ?: "All ${res.failed} lookups failed — verify your eBay API keys."
                    else -> "Updated ${res.updated} of ${res.total} items (${res.noListings} without listings, ${res.failed} errors)."
                }
            }.onFailure { e ->
                refreshMessage.value = e.message ?: "Refresh failed"
            }
            refreshProgress.value = null
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(
    nav: NavHostController,
    vm: StatsViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("Collection Stats") }) },
    ) { padding ->
        if (!state.loading && state.totalOwnedCopies == 0 && state.wishlistCount == 0) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                EmptyState(
                    icon = Icons.Outlined.Insights,
                    title = "No stats yet",
                    message = "Add movies or TV series to your library to see breakdowns by format, genre, director, decade, and collection value.",
                    actionLabel = "Scan a barcode",
                    onAction = { nav.navigate(Routes.SCAN) },
                )
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                CollectionValueCard(
                    state = state,
                    onRefreshAll = vm::refreshAllPrices,
                    onOpenSettings = {
                        nav.navigate(Routes.SETTINGS) {
                            popUpTo(nav.graph.findStartDestination().id) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                )
            }

            if (state.mostValuable.isNotEmpty()) {
                item {
                    MostValuableCard(
                        entries = state.mostValuable,
                        currencySymbol = state.ebayMarketplace.symbol,
                        spendCurrency = state.currency,
                        onOpenTitle = { key -> nav.navigate(Routes.title(key)) },
                    )
                }
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("Owned copies", state.totalOwnedCopies.toString(), Modifier.weight(1f))
                    MetricCard("Unique titles", state.uniqueOwnedTitles.toString(), Modifier.weight(1f))
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("Movies / TV", "${state.movieCount} / ${state.tvCount}", Modifier.weight(1f))
                    MetricCard("Wishlist", state.wishlistCount.toString(), Modifier.weight(1f))
                }
            }
            item {
                val hours = state.totalMovieRuntimeMinutes / 60
                val mins = state.totalMovieRuntimeMinutes % 60
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard(
                        "Total spend",
                        if (state.totalSpend > 0) Fmt.money(state.totalSpend, state.currency) else "—",
                        Modifier.weight(1f),
                    )
                    MetricCard(
                        "Movie runtime",
                        if (state.totalMovieRuntimeMinutes > 0) "${hours}h ${mins}m" else "—",
                        Modifier.weight(1f),
                    )
                }
            }

            if (state.formatBreakdown.isNotEmpty()) {
                item {
                    BreakdownCard(
                        title = "Formats",
                        rows = state.formatBreakdown.map { it.first.label to it.second },
                        max = state.totalOwnedCopies.coerceAtLeast(1),
                    )
                }
            }

            if (state.topGenres.isNotEmpty()) {
                item {
                    BreakdownCard(
                        title = "Top genres",
                        rows = state.topGenres,
                        max = state.topGenres.maxOf { it.second }.coerceAtLeast(1),
                    )
                }
            }

            if (state.topDirectors.isNotEmpty()) {
                item {
                    BreakdownCard(
                        title = "Top directors & creators",
                        rows = state.topDirectors,
                        max = state.topDirectors.maxOf { it.second }.coerceAtLeast(1),
                    )
                }
            }

            if (state.decades.isNotEmpty()) {
                item {
                    BreakdownCard(
                        title = "By decade",
                        rows = state.decades,
                        max = state.decades.maxOf { it.second }.coerceAtLeast(1),
                    )
                }
            }
        }
    }
}

@Composable
private fun CollectionValueCard(
    state: StatsUiState,
    onRefreshAll: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val marketSymbol = state.ebayMarketplace.symbol
    val chartPoints = state.collectionHistory.map { pt ->
        PriceChartPoint(
            dayKey = pt.dayKey,
            value = pt.totalValue,
            subtitle = "${pt.pricedCount} valued ${if (pt.pricedCount == 1) "copy" else "copies"}",
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Collection Value", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (state.pricedCopiesCount > 0) {
                            "${state.pricedCopiesCount} of ${state.totalOwnedCopies} owned copies valued"
                        } else {
                            "No copies valued yet"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onRefreshAll,
                    enabled = state.hasEbayKeys && state.refreshProgress == null && state.totalOwnedCopies > 0,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Refresh prices", style = MaterialTheme.typography.labelMedium)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom,
            ) {
                Column {
                    Text("Est. second-hand total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        if (state.pricedCopiesCount > 0) Fmt.money(state.estimatedCollectionValue, marketSymbol) else "—",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (state.valuedCopiesPurchaseCost > 0.0 && state.pricedCopiesCount > 0) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Paid for valued", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(Fmt.money(state.valuedCopiesPurchaseCost, state.currency), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }

            if (state.pricedCopiesCount > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.collectionTrend?.let { trend ->
                        PriceTrendBadge(trend = trend, currencySymbol = marketSymbol, prefix = "History: ")
                    }
                    if (state.valuedCopiesPurchaseCost > 0.0) {
                        PriceTrendBadge(
                            trend = PriceAnalytics.computeTrend(state.valuedCopiesPurchaseCost, state.estimatedCollectionValue),
                            currencySymbol = marketSymbol,
                            prefix = "vs Paid: ",
                        )
                    }
                }
            }

            state.refreshProgress?.let { (done, total) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { if (total > 0) done.toFloat() / total.toFloat() else 0f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Updating eBay prices: $done / $total…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.hasEbayKeys && state.isEbaySandbox) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "Sandbox (SBX) eBay keys are active — eBay's test environment has no live listings. Add Production (PRD) keys in Settings for automatic prices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        TextButton(
                            onClick = onOpenSettings,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        ) {
                            Text("Open Settings")
                        }
                    }
                }
            }

            state.refreshMessage?.let { msg ->
                Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            if (!state.hasEbayKeys && state.pricedCopiesCount == 0) {
                Text(
                    "Add eBay Client ID & Secret in Settings to value your collection using used Buy-It-Now listings, or log prices manually on any title page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (chartPoints.isNotEmpty()) {
                PriceHistoryChart(
                    points = chartPoints,
                    currencySymbol = marketSymbol,
                    referencePrice = state.valuedCopiesPurchaseCost.takeIf { it > 0.0 },
                    referenceLabel = state.valuedCopiesPurchaseCost.takeIf { it > 0.0 }?.let { "Paid ${Fmt.money(it, state.currency)}" },
                )
            }
        }
    }
}

@Composable
private fun MostValuableCard(
    entries: List<ValuedTitleEntry>,
    currencySymbol: String,
    spendCurrency: String,
    onOpenTitle: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Most valuable items", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            entries.forEachIndexed { idx, entry ->
                if (idx > 0) HorizontalDivider()
                Card(
                    onClick = { onOpenTitle(entry.titleKey) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            path = entry.posterPath,
                            contentDescription = entry.title,
                            mediaType = entry.mediaType,
                            size = "w185",
                            modifier = Modifier.width(42.dp),
                            corner = 6.dp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                entry.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                FormatBadge(entry.format)
                                entry.edition?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                Fmt.money(entry.estimatedValue, currencySymbol),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            entry.purchasePrice?.takeIf { it > 0.0 }?.let { paid ->
                                Text(
                                    "Paid ${Fmt.money(paid, spendCurrency)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BreakdownCard(
    title: String,
    rows: List<Pair<String, Int>>,
    max: Int,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            rows.forEach { (name, count) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            count.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (count.toFloat() / max.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp),
                    )
                }
            }
        }
    }
}
