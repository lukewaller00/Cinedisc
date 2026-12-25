package com.cinedisc.app.ui.detail

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import coil.compose.AsyncImage
import com.cinedisc.app.data.local.CollectionItemEntity
import com.cinedisc.app.data.local.CreditEntity
import com.cinedisc.app.data.local.ItemStatus
import com.cinedisc.app.data.local.MediaType
import com.cinedisc.app.data.local.PricePointEntity
import com.cinedisc.app.data.local.SeasonEntity
import com.cinedisc.app.data.local.TitleEntity
import com.cinedisc.app.data.remote.TmdbApi
import com.cinedisc.app.data.repository.CollectionRepository
import com.cinedisc.app.data.repository.PricingRepository
import com.cinedisc.app.data.repository.TitleRepository
import com.cinedisc.app.data.settings.AppSettings
import com.cinedisc.app.data.settings.EbayMarketplace
import com.cinedisc.app.data.settings.SettingsRepository
import com.cinedisc.app.domain.PriceAnalytics
import com.cinedisc.app.domain.formatSeasons
import com.cinedisc.app.ui.components.EmptyState
import com.cinedisc.app.ui.components.Fmt
import com.cinedisc.app.ui.components.FormatBadge
import com.cinedisc.app.ui.components.PosterImage
import com.cinedisc.app.ui.components.PriceChartPoint
import com.cinedisc.app.ui.components.PriceHistoryChart
import com.cinedisc.app.ui.components.PriceTrendBadge
import com.cinedisc.app.ui.components.ProfileImage
import com.cinedisc.app.ui.components.RatingPill
import com.cinedisc.app.ui.components.SectionHeader
import com.cinedisc.app.ui.components.cinediscCardBorder
import com.cinedisc.app.ui.components.metacriticColor
import com.cinedisc.app.ui.navigation.ItemPrefill
import com.cinedisc.app.ui.navigation.Routes
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.LocalCinediscColors
import com.cinedisc.app.ui.theme.RatingColors
import com.cinedisc.app.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TitleDetailUiState(
    val title: TitleEntity? = null,
    val items: List<CollectionItemEntity> = emptyList(),
    val credits: List<CreditEntity> = emptyList(),
    val seasons: List<SeasonEntity> = emptyList(),
    val priceHistoryByItem: Map<String, List<PricePointEntity>> = emptyMap(),
    val refreshingPriceIds: Set<String> = emptySet(),
    val priceFeedbackByItem: Map<String, String> = emptyMap(),
    val hasEbayKeys: Boolean = false,
    val isEbaySandbox: Boolean = false,
    val ebayMarketplace: EbayMarketplace = EbayMarketplace.UK,
    val currency: String = "£",
    val refreshing: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class TitleDetailViewModel @Inject constructor(
    private val titles: TitleRepository,
    private val collection: CollectionRepository,
    private val pricing: PricingRepository,
    settings: SettingsRepository,
    handle: SavedStateHandle,
) : ViewModel() {

    val key: String = Uri.decode(checkNotNull(handle["key"]))
    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)
    private val refreshingPriceIds = MutableStateFlow<Set<String>>(emptySet())
    private val priceFeedback = MutableStateFlow<Map<String, String>>(emptyMap())

    private val pricingState = combine(
        pricing.observeAll(),
        refreshingPriceIds,
        priceFeedback,
    ) { allPrices, refIds, feedback -> Triple(allPrices, refIds, feedback) }

    val state: StateFlow<TitleDetailUiState> = combine(
        collection.observeTitleWithItems(key),
        titles.observeCredits(key),
        titles.observeSeasons(key),
        combine(settings.settings, pricingState) { prefs, ps -> prefs to ps },
        combine(refreshing, error) { r, e -> r to e },
    ) { twi, credits, seasons, (prefs: AppSettings, ps), (isRefreshing, err) ->
        val (allPrices, refIds, feedback) = ps
        val itemIds = twi?.items?.map { it.id }?.toSet().orEmpty()
        val grouped = allPrices.filter { it.itemId in itemIds }.groupBy { it.itemId }
        TitleDetailUiState(
            title = twi?.title,
            items = twi?.items.orEmpty(),
            credits = credits,
            seasons = seasons,
            priceHistoryByItem = grouped,
            refreshingPriceIds = refIds,
            priceFeedbackByItem = feedback,
            hasEbayKeys = prefs.hasEbayKeys,
            isEbaySandbox = prefs.isEbaySandbox,
            ebayMarketplace = prefs.ebayMarketplace,
            currency = prefs.currency,
            refreshing = isRefreshing,
            error = err,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TitleDetailUiState())

    init {
        load(force = false)
    }

    fun refresh() = load(force = true)

    private fun load(force: Boolean) {
        viewModelScope.launch {
            refreshing.value = true
            error.value = null
            runCatching { titles.ensure(key, force = force) }
                .onFailure { e -> error.value = e.message }
            refreshing.value = false
        }
    }

    fun refreshCopyPrice(item: CollectionItemEntity) {
        viewModelScope.launch {
            refreshingPriceIds.update { it + item.id }
            priceFeedback.update { it - item.id }
            pricing.refreshItemPrice(item, state.value.title)
                .onSuccess { point ->
                    if (point == null) {
                        priceFeedback.update { it + (item.id to "No matching used eBay listings found.") }
                    }
                }
                .onFailure { e ->
                    priceFeedback.update { it + (item.id to (e.message ?: "Price lookup failed")) }
                }
            refreshingPriceIds.update { it - item.id }
        }
    }

    fun recordManualPrice(itemId: String, amount: Double) {
        viewModelScope.launch {
            priceFeedback.update { it - itemId }
            pricing.recordManualValuation(itemId, amount, state.value.ebayMarketplace.currencyCode)
        }
    }

    fun markOwned(itemId: String) = viewModelScope.launch { collection.markOwned(itemId) }
    fun deleteItem(itemId: String) = viewModelScope.launch { collection.delete(itemId) }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TitleDetailScreen(
    nav: NavHostController,
    vm: TitleDetailViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var manualPriceItemId by remember { mutableStateOf<String?>(null) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    val listState = rememberLazyListState()
    val topBarFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 280f).coerceIn(0f, 1f)
        }
    }

    val title = state.title
    val hasBackdrop = title != null && TmdbApi.backdrop(title.backdropPath) != null
    val ownedCopies = remember(state.items) { state.items.filter { it.status == ItemStatus.OWNED } }
    val cast = remember(state.credits) { state.credits.filter { it.role == "Cast" } }
    val crew = remember(state.credits) { state.credits.filter { it.role != "Cast" } }

    val ownedSeasonNumbers = remember(ownedCopies, state.seasons) {
        val regular = state.seasons.filter { it.seasonNumber > 0 }.map { it.seasonNumber }.toSet()
        if (ownedCopies.any { it.completeSeries }) regular
        else ownedCopies.flatMap { it.seasonNumbers }.toSet()
    }

    val validImdbId = title?.imdbId?.takeIf { TitleRepository.IMDB_TITLE_ID_REGEX.matches(it) }
    val hasExternalLinks = validImdbId != null || (title != null && title.tmdbId > 0)

    val topBarBg = if (hasBackdrop) {
        MaterialTheme.colorScheme.surfaceContainer.copy(alpha = topBarFraction)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val topBarContent = if (hasBackdrop) {
        lerp(Color.White, MaterialTheme.colorScheme.onSurface, topBarFraction)
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val iconPillBg = if (hasBackdrop && topBarFraction < 0.7f) {
        Color.Black.copy(alpha = 0.4f * (1f - topBarFraction))
    } else {
        Color.Transparent
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            if (title == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 88.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.refreshing) {
                        CircularProgressIndicator()
                    } else {
                        EmptyState(
                            icon = Icons.Default.Refresh,
                            title = "Couldn't load title",
                            message = state.error ?: "Title details aren't available offline yet.",
                            actionLabel = "Retry",
                            onAction = vm::refresh,
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(bottom = CinediscSpacing.xl),
                ) {
                    // Edge-to-edge cinema hero
                    item {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            val backdropUrl = TmdbApi.backdrop(title.backdropPath)
                            if (backdropUrl != null) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(240.dp),
                                ) {
                                    AsyncImage(
                                        model = backdropUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    // Top scrim protects transparent TopAppBar icons over bright scenes
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(104.dp)
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Black.copy(alpha = 0.55f),
                                                        Color.Transparent,
                                                    ),
                                                ),
                                            ),
                                    )
                                    // Bottom gradient melts hero into page canvas
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(
                                                        Color.Transparent,
                                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                                        MaterialTheme.colorScheme.surface,
                                                    ),
                                                ),
                                            ),
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = CinediscSpacing.lg,
                                        end = CinediscSpacing.lg,
                                        top = if (backdropUrl != null) 144.dp else 104.dp,
                                        bottom = CinediscSpacing.sm,
                                    ),
                                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
                                verticalAlignment = Alignment.Bottom,
                            ) {
                                PosterImage(
                                    path = title.posterPath,
                                    contentDescription = title.title,
                                    mediaType = title.mediaType,
                                    size = "w500",
                                    modifier = Modifier.width(120.dp),
                                    corner = 12.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(CinediscSpacing.optical),
                                ) {
                                    Text(
                                        title.title,
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    title.originalTitle?.let { orig ->
                                        Text(
                                            orig,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    val facts = buildList {
                                        title.year?.let { add(it.toString()) }
                                        if (title.mediaType == MediaType.TV) {
                                            title.seasonCount?.let { sc ->
                                                val eps = title.episodeCount?.let { " · $it eps" } ?: ""
                                                add("$sc season${if (sc == 1) "" else "s"}$eps")
                                            }
                                            Fmt.runtime(title.runtime).takeIf { it.isNotEmpty() }?.let { add("${it}/ep") }
                                        } else {
                                            Fmt.runtime(title.runtime).takeIf { it.isNotEmpty() }?.let { add(it) }
                                        }
                                    }.joinToString(" · ")
                                    if (facts.isNotEmpty()) {
                                        Text(facts, style = MaterialTheme.typography.bodyMedium.tabular())
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            color = if (title.mediaType == MediaType.TV) {
                                                MaterialTheme.colorScheme.tertiaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            },
                                            shape = MaterialTheme.shapes.extraSmall,
                                        ) {
                                            Text(
                                                if (title.mediaType == MediaType.TV) "TV Series" else "Movie",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xxs),
                                            )
                                        }
                                        title.certification?.let { cert ->
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                                shape = MaterialTheme.shapes.extraSmall,
                                            ) {
                                                Text(
                                                    cert,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xxs),
                                                )
                                            }
                                        }
                                    }
                                    title.directors?.let { dir ->
                                        Text(
                                            (if (title.mediaType == MediaType.TV) "Created by " else "Directed by ") + dir,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (state.refreshing) {
                        item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    }

                    // Genres
                    if (title.genreList.isNotEmpty()) {
                        item {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.sm),
                                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                                verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                            ) {
                                title.genreList.forEach { genre ->
                                    SuggestionChip(onClick = {}, label = { Text(genre) })
                                }
                            }
                        }
                    }

                    // Ratings row
                    val hasRatings = title.imdbRating != null || title.rtScore != null || title.metascore != null || title.tmdbRating != null
                    if (hasRatings) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.md),
                                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                            ) {
                                title.imdbRating?.let {
                                    RatingPill(
                                        label = "IMDb",
                                        value = "%.1f".format(it),
                                        color = RatingColors.imdb,
                                        sub = title.imdbVotes?.let { v -> "$v votes" },
                                    )
                                }
                                title.rtScore?.let { rt ->
                                    RatingPill(
                                        label = "Rotten Tomatoes",
                                        value = "$rt%",
                                        color = if (rt >= 60) RatingColors.rtFresh else RatingColors.rtRotten,
                                        sub = if (rt >= 60) "Fresh" else "Rotten",
                                    )
                                }
                                title.metascore?.let { mc ->
                                    RatingPill(
                                        label = "Metacritic",
                                        value = mc.toString(),
                                        color = metacriticColor(mc),
                                        sub = "/ 100",
                                    )
                                }
                                title.tmdbRating?.let {
                                    RatingPill(
                                        label = "TMDB",
                                        value = "%.1f".format(it),
                                        color = RatingColors.tmdb,
                                        sub = "/ 10",
                                    )
                                }
                            }
                        }
                    }

                    // Your copies
                    item {
                        SectionHeader("Your copies")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = CinediscSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                        ) {
                            Button(
                                onClick = { nav.navigate(Routes.newItem(vm.key, ItemStatus.OWNED)) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(CinediscSpacing.optical))
                                Text("Add to Library")
                            }
                            OutlinedButton(
                                onClick = { nav.navigate(Routes.newItem(vm.key, ItemStatus.WISHLIST)) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Default.FavoriteBorder, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(CinediscSpacing.optical))
                                Text("Wishlist")
                            }
                        }
                        Spacer(Modifier.height(CinediscSpacing.md))
                    }

                    if (state.items.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.medium,
                                border = cinediscCardBorder(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = CinediscSpacing.lg),
                            ) {
                                Text(
                                    "You don't have any copies in your library or wishlist yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(CinediscSpacing.lg),
                                )
                            }
                        }
                    } else {
                        items(state.items, key = { it.id }) { item ->
                            CopyCard(
                                item = item,
                                isTv = title.mediaType == MediaType.TV,
                                currency = state.currency,
                                onEdit = { nav.navigate(Routes.editItem(item.id)) },
                                onMarkOwned = { vm.markOwned(item.id) },
                                onDelete = { pendingDeleteId = item.id },
                                modifier = Modifier.padding(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.xs),
                            )
                        }
                    }

                    // Second-hand Value & Price History (for owned copies)
                    if (ownedCopies.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(CinediscSpacing.md))
                            SectionHeader("Second-hand Value & Price History")
                        }
                        items(ownedCopies, key = { "price:${it.id}" }) { item ->
                            val history = state.priceHistoryByItem[item.id].orEmpty()
                            val ebaySearchQuery = buildString {
                                if (!item.barcode.isNullOrBlank()) append(item.barcode)
                                else {
                                    append(title.title)
                                    append(' ')
                                    append(item.format.label)
                                }
                            }
                            CopyValuationCard(
                                item = item,
                                showCopySubtitle = ownedCopies.size > 1,
                                history = history,
                                marketplace = state.ebayMarketplace,
                                currency = state.currency,
                                hasEbayKeys = state.hasEbayKeys,
                                isEbaySandbox = state.isEbaySandbox,
                                refreshing = item.id in state.refreshingPriceIds,
                                feedback = state.priceFeedbackByItem[item.id],
                                onRefresh = { vm.refreshCopyPrice(item) },
                                onLogManual = { manualPriceItemId = item.id },
                                onCheckEbay = {
                                    val url = "https://www.${state.ebayMarketplace.siteDomain}/sch/i.html?_nkw=${Uri.encode(ebaySearchQuery)}&LH_Sold=1&LH_Complete=1"
                                    runCatching { uriHandler.openUri(url) }
                                },
                                onOpenSettings = {
                                    nav.navigate(Routes.SETTINGS) {
                                        popUpTo(nav.graph.findStartDestination().id) { inclusive = false }
                                        launchSingleTop = true
                                    }
                                },
                                modifier = Modifier.padding(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.xs),
                            )
                        }
                    }

                    // TV Seasons section
                    if (title.mediaType == MediaType.TV && state.seasons.isNotEmpty()) {
                        val regularSeasons = state.seasons.filter { it.seasonNumber > 0 }
                        val ownedCount = regularSeasons.count { it.seasonNumber in ownedSeasonNumbers }
                        item {
                            Spacer(Modifier.height(CinediscSpacing.md))
                            SectionHeader(
                                text = "Seasons",
                                trailing = {
                                    if (regularSeasons.isNotEmpty()) {
                                        val semantic = LocalCinediscColors.current
                                        val complete = ownedCount == regularSeasons.size
                                        Surface(
                                            color = if (complete) semantic.positiveContainer else MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = if (complete) semantic.onPositiveContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                            shape = MaterialTheme.shapes.small,
                                        ) {
                                            Text(
                                                "$ownedCount of ${regularSeasons.size} owned",
                                                style = MaterialTheme.typography.labelMedium.tabular(),
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
                                            )
                                        }
                                    }
                                },
                            )
                        }
                        items(state.seasons, key = { "${it.titleKey}:${it.seasonNumber}" }) { season ->
                            val isOwned = season.seasonNumber in ownedSeasonNumbers
                            SeasonRow(
                                season = season,
                                owned = isOwned,
                                onQuickAdd = {
                                    nav.navigate(
                                        Routes.newItem(
                                            vm.key,
                                            ItemStatus.OWNED,
                                            ItemPrefill(seasons = season.seasonNumber.toString()),
                                        ),
                                    )
                                },
                                modifier = Modifier.padding(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.xs),
                            )
                        }
                    }

                    // Synopsis
                    if (!title.tagline.isNullOrBlank() || !title.overview.isNullOrBlank()) {
                        item {
                            Spacer(Modifier.height(CinediscSpacing.md))
                            SectionHeader("Synopsis")
                            Column(
                                modifier = Modifier.padding(horizontal = CinediscSpacing.lg),
                                verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                            ) {
                                title.tagline?.let {
                                    Text(
                                        "\"$it\"",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontStyle = FontStyle.Italic,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                title.overview?.takeIf { it.isNotBlank() }?.let {
                                    Text(
                                        it,
                                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = MaterialTheme.typography.bodyLarge.lineHeight),
                                    )
                                }
                            }
                        }
                    }

                    // Cast carousel
                    if (cast.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(CinediscSpacing.md))
                            SectionHeader("Cast")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = CinediscSpacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                            ) {
                                items(cast, key = { "${it.personId}:${it.role}" }) { credit ->
                                    PersonCreditTile(
                                        credit = credit,
                                        subtitle = credit.character,
                                        onClick = { nav.navigate(Routes.person(credit.personId)) },
                                    )
                                }
                            }
                        }
                    }

                    // Key Crew
                    if (crew.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(CinediscSpacing.md))
                            SectionHeader("Crew")
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = CinediscSpacing.lg),
                                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                            ) {
                                items(crew, key = { "${it.personId}:${it.role}" }) { credit ->
                                    PersonCreditTile(
                                        credit = credit,
                                        subtitle = credit.role,
                                        onClick = { nav.navigate(Routes.person(credit.personId)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Translucent-to-solid overlay TopAppBar
            TopAppBar(
                title = {
                    val showTitle = !hasBackdrop || topBarFraction > 0.65f
                    if (showTitle) {
                        Text(
                            title?.title ?: "Details",
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { nav.popBackStack() },
                        modifier = Modifier
                            .padding(start = CinediscSpacing.xs)
                            .clip(CircleShape)
                            .background(iconPillBg),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = topBarContent,
                        )
                    }
                },
                actions = {
                    if (title != null) {
                        IconButton(
                            onClick = vm::refresh,
                            enabled = !state.refreshing,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(iconPillBg),
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh metadata", tint = topBarContent)
                        }
                        if (hasExternalLinks) {
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier
                                        .padding(end = CinediscSpacing.xs)
                                        .clip(CircleShape)
                                        .background(iconPillBg),
                                ) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More links", tint = topBarContent)
                                }
                                DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                                    validImdbId?.let { imdb ->
                                        DropdownMenuItem(
                                            text = { Text("Open on IMDb") },
                                            trailingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp)) },
                                            onClick = {
                                                showOverflowMenu = false
                                                runCatching { uriHandler.openUri("https://www.imdb.com/title/$imdb/") }
                                            },
                                        )
                                    }
                                    if (title.tmdbId > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Open on TMDB") },
                                            trailingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp)) },
                                            onClick = {
                                                showOverflowMenu = false
                                                runCatching {
                                                    uriHandler.openUri("https://www.themoviedb.org/${title.mediaType.prefix}/${title.tmdbId}")
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = topBarBg,
                    titleContentColor = topBarContent,
                ),
            )
        }
    }

    pendingDeleteId?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text("Remove copy?") },
            text = { Text("This copy will be removed from your collection.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteItem(id)
                    pendingDeleteId = null
                }) { Text("Remove") }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text("Cancel") }
            },
        )
    }

    manualPriceItemId?.let { itemId ->
        var amountInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { manualPriceItemId = null },
            title = { Text("Log current market price") },
            text = {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("Price (${state.ebayMarketplace.symbol})") },
                    placeholder = { Text("e.g. 9.99") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                val parsed = amountInput.trim().replace(',', '.').toDoubleOrNull()
                TextButton(
                    onClick = {
                        if (parsed != null && parsed > 0.0) vm.recordManualPrice(itemId, parsed)
                        manualPriceItemId = null
                    },
                    enabled = parsed != null && parsed > 0.0,
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { manualPriceItemId = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun CopyValuationCard(
    item: CollectionItemEntity,
    showCopySubtitle: Boolean,
    history: List<PricePointEntity>,
    marketplace: EbayMarketplace,
    currency: String,
    hasEbayKeys: Boolean,
    isEbaySandbox: Boolean,
    refreshing: Boolean,
    feedback: String?,
    onRefresh: () -> Unit,
    onLogManual: () -> Unit,
    onCheckEbay: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val latest = history.lastOrNull()
    val earliest = history.firstOrNull()
    val symbol = marketplace.symbol
    val chartPoints = remember(history) {
        history.map { p ->
            val sub = if (p.source == "MANUAL") {
                "Manual entry"
            } else {
                "${p.sampleCount} used listings (${Fmt.money(p.lowPrice, symbol)}–${Fmt.money(p.highPrice, symbol)})"
            }
            PriceChartPoint(dayKey = p.dayKey, value = p.medianPrice, subtitle = sub)
        }
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = cinediscCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(CinediscSpacing.lg), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xxs)) {
                    if (showCopySubtitle) {
                        val copyLabel = listOfNotNull(item.format.label, item.edition?.takeIf(String::isNotBlank)).joinToString(" · ")
                        Text(copyLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        if (latest != null) "Est. used value: ${Fmt.money(latest.medianPrice, symbol)}" else "No valuation yet",
                        style = MaterialTheme.typography.headlineSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                    )
                    if (latest != null) {
                        val sub = if (latest.source == "MANUAL") {
                            "Manual valuation · ${Fmt.date(latest.recordedAt)}"
                        } else {
                            "Range ${Fmt.money(latest.lowPrice, symbol)}–${Fmt.money(latest.highPrice, symbol)} · ${latest.sampleCount} eBay listings"
                        }
                        Text(sub, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                }
            }

            if (latest != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                    if (history.size >= 2 && earliest != null) {
                        PriceTrendBadge(
                            trend = PriceAnalytics.computeTrend(earliest.medianPrice, latest.medianPrice),
                            currencySymbol = symbol,
                            prefix = "History: ",
                        )
                    }
                    item.price?.takeIf { it > 0.0 }?.let { paid ->
                        PriceTrendBadge(
                            trend = PriceAnalytics.computeTrend(paid, latest.medianPrice),
                            currencySymbol = symbol,
                            prefix = "vs Paid: ",
                        )
                    }
                }
            }

            if (chartPoints.isNotEmpty()) {
                PriceHistoryChart(
                    points = chartPoints,
                    currencySymbol = symbol,
                    referencePrice = item.price,
                    referenceLabel = item.price?.takeIf { it > 0.0 }?.let { "Paid ${Fmt.money(it, currency)}" },
                )
            } else if (!hasEbayKeys) {
                Text(
                    "Add eBay Developer API keys in Settings to estimate live second-hand prices, or log a price manually to start tracking value.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (hasEbayKeys && isEbaySandbox) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(CinediscSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                    ) {
                        Text(
                            "Sandbox (SBX) eBay keys are active — eBay's test environment has no live listings. Add Production (PRD) keys in Settings for automatic prices, or log a price manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        TextButton(onClick = onOpenSettings) {
                            Text("Open Settings")
                        }
                    }
                }
            }

            feedback?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !refreshing && hasEbayKeys,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(CinediscSpacing.optical))
                    Text("eBay price", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onLogManual,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Edit, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(CinediscSpacing.optical))
                    Text("Log price", maxLines = 1)
                }
                FilledTonalIconButton(onClick = onCheckEbay) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "View sold listings on eBay")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CopyCard(
    item: CollectionItemEntity,
    isTv: Boolean,
    currency: String,
    onEdit: () -> Unit,
    onMarkOwned: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalCinediscColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = cinediscCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(CinediscSpacing.lg), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    FormatBadge(item.format)
                    Surface(
                        color = if (item.status == ItemStatus.OWNED) semantic.positiveContainer else MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = if (item.status == ItemStatus.OWNED) semantic.onPositiveContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(
                            if (item.status == ItemStatus.OWNED) "Owned" else "Wishlist",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xxs),
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit copy", modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete copy", modifier = Modifier.size(20.dp))
                    }
                }
            }

            item.edition?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }

            if (isTv) {
                val seasonLabel = formatSeasons(item.seasonNumbers, item.completeSeries)
                if (seasonLabel.isNotBlank()) {
                    Text(seasonLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            val chips = buildList {
                item.region?.takeIf { it.isNotBlank() }?.let { add("Region $it") }
                item.discCount?.let { add("$it disc${if (it == 1) "" else "s"}") }
                item.condition?.let { add(it.label) }
                item.location?.takeIf { it.isNotBlank() }?.let { add("Shelf: $it") }
                item.tagList.forEach { tag -> add("#$tag") }
                item.price?.let { add(Fmt.money(it, currency)) }
                item.purchaseDate?.let { add(Fmt.date(it)) }
                item.barcode?.takeIf { it.isNotBlank() }?.let { add("UPC $it") }
            }
            if (chips.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                ) {
                    chips.forEach { label ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.extraSmall,
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
                            )
                        }
                    }
                }
            }

            item.notes?.takeIf { it.isNotBlank() }?.let {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(CinediscSpacing.md),
                    )
                }
            }

            if (item.status == ItemStatus.WISHLIST) {
                FilledTonalButton(
                    onClick = onMarkOwned,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(CinediscSpacing.sm))
                    Text("Mark as Owned")
                }
            }
        }
    }
}

@Composable
private fun SeasonRow(
    season: SeasonEntity,
    owned: Boolean,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalCinediscColors.current
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = cinediscCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CinediscSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                path = season.posterPath,
                contentDescription = season.name,
                mediaType = MediaType.TV,
                size = "w185",
                modifier = Modifier.width(48.dp),
                corner = 8.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xxs)) {
                Text(season.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val info = buildList {
                    season.year?.let { add(it.toString()) }
                    season.episodeCount?.let { add("$it episodes") }
                }.joinToString(" · ")
                if (info.isNotEmpty()) {
                    Text(info, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (owned) {
                Surface(
                    color = semantic.positiveContainer,
                    contentColor = semantic.onPositiveContainer,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = CinediscSpacing.sm, vertical = CinediscSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                    ) {
                        Icon(Icons.Default.Check, null, Modifier.size(14.dp))
                        Text("Owned", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else if (season.seasonNumber > 0) {
                AssistChip(
                    onClick = onQuickAdd,
                    label = { Text("Add") },
                    leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(16.dp)) },
                )
            }
        }
    }
}

@Composable
private fun PersonCreditTile(
    credit: CreditEntity,
    subtitle: String?,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(96.dp)
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick)
            .padding(CinediscSpacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProfileImage(
            path = credit.profilePath,
            modifier = Modifier.size(72.dp),
        )
        Spacer(Modifier.height(CinediscSpacing.sm))
        Text(
            credit.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
