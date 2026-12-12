package com.collector.app.ui.detail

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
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
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.CreditEntity
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.MediaType
import com.collector.app.data.local.PricePointEntity
import com.collector.app.data.local.SeasonEntity
import com.collector.app.data.local.TitleEntity
import com.collector.app.data.remote.TmdbApi
import com.collector.app.data.repository.CollectionRepository
import com.collector.app.data.repository.PricingRepository
import com.collector.app.data.repository.TitleRepository
import com.collector.app.data.settings.AppSettings
import com.collector.app.data.settings.EbayMarketplace
import com.collector.app.data.settings.SettingsRepository
import com.collector.app.domain.PriceAnalytics
import com.collector.app.domain.formatSeasons
import com.collector.app.ui.components.EmptyState
import com.collector.app.ui.components.Fmt
import com.collector.app.ui.components.FormatBadge
import com.collector.app.ui.components.PosterImage
import com.collector.app.ui.components.PriceChartPoint
import com.collector.app.ui.components.PriceHistoryChart
import com.collector.app.ui.components.PriceTrendBadge
import com.collector.app.ui.components.ProfileImage
import com.collector.app.ui.components.RatingPill
import com.collector.app.ui.components.SectionHeader
import com.collector.app.ui.components.metacriticColor
import com.collector.app.ui.navigation.ItemPrefill
import com.collector.app.ui.navigation.Routes
import com.collector.app.ui.theme.RatingColors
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

    val title = state.title
    val ownedCopies = remember(state.items) { state.items.filter { it.status == ItemStatus.OWNED } }
    val wishlistCopies = remember(state.items) { state.items.filter { it.status == ItemStatus.WISHLIST } }
    val cast = remember(state.credits) { state.credits.filter { it.role == "Cast" } }
    val crew = remember(state.credits) { state.credits.filter { it.role != "Cast" } }

    val ownedSeasonNumbers = remember(ownedCopies, state.seasons) {
        val regular = state.seasons.filter { it.seasonNumber > 0 }.map { it.seasonNumber }.toSet()
        if (ownedCopies.any { it.completeSeries }) regular
        else ownedCopies.flatMap { it.seasonNumbers }.toSet()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title?.title ?: "Details",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (title != null) {
                        IconButton(onClick = vm::refresh, enabled = !state.refreshing) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh metadata")
                        }
                        title.imdbId?.takeIf { TitleRepository.IMDB_TITLE_ID_REGEX.matches(it) }?.let { imdb ->
                            TextButton(onClick = {
                                runCatching { uriHandler.openUri("https://www.imdb.com/title/$imdb/") }
                            }) {
                                Text("IMDb")
                                Spacer(Modifier.width(2.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(14.dp))
                            }
                        }
                        if (title.tmdbId > 0) {
                            TextButton(onClick = {
                                runCatching {
                                    uriHandler.openUri("https://www.themoviedb.org/${title.mediaType.prefix}/${title.tmdbId}")
                                }
                            }) {
                                Text("TMDB")
                                Spacer(Modifier.width(2.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(14.dp))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                ),
            )
        },
    ) { padding ->
        if (title == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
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
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 36.dp),
        ) {
            if (state.refreshing) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            }

            // Header with backdrop + poster
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    val backdropUrl = TmdbApi.backdrop(title.backdropPath)
                    if (backdropUrl != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                        ) {
                            AsyncImage(
                                model = backdropUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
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
                                start = 16.dp,
                                end = 16.dp,
                                top = if (backdropUrl != null) 96.dp else 16.dp,
                                bottom = 8.dp,
                            ),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        PosterImage(
                            path = title.posterPath,
                            contentDescription = title.title,
                            mediaType = title.mediaType,
                            size = "w500",
                            modifier = Modifier.width(120.dp),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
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
                                Text(facts, style = MaterialTheme.typography.bodyMedium)
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(
                                    color = if (title.mediaType == MediaType.TV) {
                                        MaterialTheme.colorScheme.tertiaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                    shape = RoundedCornerShape(6.dp),
                                ) {
                                    Text(
                                        if (title.mediaType == MediaType.TV) "TV Series" else "Movie",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                                title.certification?.let { cert ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(6.dp),
                                    ) {
                                        Text(
                                            cert,
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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

            // Genres
            if (title.genreList.isNotEmpty()) {
                item {
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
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
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { nav.navigate(Routes.newItem(vm.key, ItemStatus.OWNED)) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add to Library")
                    }
                    OutlinedButton(
                        onClick = { nav.navigate(Routes.newItem(vm.key, ItemStatus.WISHLIST)) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Default.FavoriteBorder, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Wishlist")
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (state.items.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                    ) {
                        Text(
                            "You don't have any copies in your library or wishlist yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                    )
                }
            }

            // Second-hand Value & Price History (for owned copies)
            if (ownedCopies.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(12.dp))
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp),
                    )
                }
            }

            // TV Seasons section
            if (title.mediaType == MediaType.TV && state.seasons.isNotEmpty()) {
                val regularSeasons = state.seasons.filter { it.seasonNumber > 0 }
                val ownedCount = regularSeasons.count { it.seasonNumber in ownedSeasonNumbers }
                item {
                    Spacer(Modifier.height(12.dp))
                    SectionHeader(
                        text = "Seasons",
                        trailing = {
                            if (regularSeasons.isNotEmpty()) {
                                Surface(
                                    color = if (ownedCount == regularSeasons.size) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(
                                        "$ownedCount of ${regularSeasons.size} owned",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }

            // Synopsis
            if (!title.tagline.isNullOrBlank() || !title.overview.isNullOrBlank()) {
                item {
                    Spacer(Modifier.height(12.dp))
                    SectionHeader("Synopsis")
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                            Text(it, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            // Cast carousel
            if (cast.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(12.dp))
                    SectionHeader("Cast")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
                    Spacer(Modifier.height(12.dp))
                    SectionHeader("Crew")
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    if (showCopySubtitle) {
                        val copyLabel = listOfNotNull(item.format.label, item.edition?.takeIf(String::isNotBlank)).joinToString(" · ")
                        Text(copyLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        if (latest != null) "Est. used value: ${Fmt.money(latest.medianPrice, symbol)}" else "No valuation yet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (latest != null) {
                        val sub = if (latest.source == "MANUAL") {
                            "Manual valuation · ${Fmt.date(latest.recordedAt)}"
                        } else {
                            "Range ${Fmt.money(latest.lowPrice, symbol)}–${Fmt.money(latest.highPrice, symbol)} · ${latest.sampleCount} eBay listings"
                        }
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }

            if (latest != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            "Sandbox (SBX) eBay keys are active — eBay's test environment has no live listings. Add Production (PRD) keys in Settings for automatic prices, or log a price manually.",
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

            feedback?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(
                    onClick = onRefresh,
                    enabled = !refreshing && hasEbayKeys,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Refresh, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("eBay price", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onLogManual,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Default.Edit, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log price", style = MaterialTheme.typography.labelMedium)
                }
                OutlinedButton(
                    onClick = onCheckEbay,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "View sold listings on eBay", modifier = Modifier.size(16.dp))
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
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FormatBadge(item.format)
                    Surface(
                        color = if (item.status == ItemStatus.OWNED) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        },
                        shape = RoundedCornerShape(4.dp),
                    ) {
                        Text(
                            if (item.status == ItemStatus.OWNED) "Owned" else "Wishlist",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                Row {
                    if (item.status == ItemStatus.WISHLIST) {
                        FilledTonalButton(
                            onClick = onMarkOwned,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp),
                        ) {
                            Icon(Icons.Default.Check, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("I bought it", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit copy", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete copy", modifier = Modifier.size(18.dp))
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
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    chips.forEach { label ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp),
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            item.notes?.takeIf { it.isNotBlank() }?.let {
                HorizontalDivider()
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PosterImage(
                path = season.posterPath,
                contentDescription = season.name,
                mediaType = MediaType.TV,
                size = "w185",
                modifier = Modifier.width(52.dp),
                corner = 6.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(season.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                val info = buildList {
                    season.year?.let { add(it.toString()) }
                    season.episodeCount?.let { add("$it episodes") }
                }.joinToString(" · ")
                if (info.isNotEmpty()) {
                    Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (owned) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(Icons.Default.Check, null, Modifier.size(14.dp))
                        Text("Owned", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else if (season.seasonNumber > 0) {
                AssistChip(
                    onClick = onQuickAdd,
                    label = { Text("Missing · Add") },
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
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ProfileImage(
            path = credit.profilePath,
            modifier = Modifier.size(76.dp),
        )
        Spacer(Modifier.height(6.dp))
        Text(
            credit.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        subtitle?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
