package com.cinedisc.app.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.cinedisc.app.data.local.ItemStatus
import com.cinedisc.app.data.local.MediaType
import com.cinedisc.app.data.repository.MissingApiKeyException
import com.cinedisc.app.data.repository.SearchHit
import com.cinedisc.app.data.repository.TitleRepository
import com.cinedisc.app.data.settings.SettingsRepository
import com.cinedisc.app.domain.BarcodeLookup
import com.cinedisc.app.ui.components.EmptyState
import com.cinedisc.app.ui.components.PosterImage
import com.cinedisc.app.ui.components.cinediscCardBorder
import com.cinedisc.app.ui.navigation.ItemPrefill
import com.cinedisc.app.ui.navigation.Routes
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.RatingColors
import com.cinedisc.app.ui.theme.rememberWindowWidthTier
import com.cinedisc.app.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SearchUiState(
    val query: String = "",
    val mediaTypeFilter: MediaType? = null,
    val results: List<SearchHit> = emptyList(),
    val loading: Boolean = false,
    val preparingKey: String? = null,
    val error: String? = null,
    val missingKey: Boolean = false,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val titles: TitleRepository,
    private val barcodeLookup: BarcodeLookup,
    private val settings: SettingsRepository,
    handle: SavedStateHandle,
) : ViewModel() {

    val status: ItemStatus = handle.get<String>("status")
        ?.let { runCatching { ItemStatus.valueOf(it) }.getOrNull() }
        ?: ItemStatus.OWNED

    val barcode: String? = handle.get<String>("barcode")?.takeIf { it.isNotBlank() }
    val prefill: ItemPrefill = ItemPrefill(
        barcode = barcode,
        format = handle.get<String>("format")?.takeIf { it.isNotBlank() },
        edition = handle.get<String>("edition")?.takeIf { it.isNotBlank() },
        seasons = handle.get<String>("seasons")?.takeIf { it.isNotBlank() },
        complete = handle.get<Boolean>("complete") ?: false,
        region = handle.get<String>("region")?.takeIf { it.isNotBlank() },
    )
    private val initialQuery: String = handle.get<String>("query").orEmpty()

    private val queryFlow = MutableStateFlow(initialQuery)
    private val filterFlow = MutableStateFlow<MediaType?>(null)

    private val _state = MutableStateFlow(SearchUiState(query = initialQuery))
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            combine(queryFlow.debounce(350), filterFlow, settings.settings) { q, filter, _ -> q to filter }
                .collectLatest { (q, filter) -> executeSearch(q, filter) }
        }
    }

    fun setQuery(q: String) {
        queryFlow.value = q
        _state.update { it.copy(query = q) }
    }

    fun setMediaType(type: MediaType?) {
        filterFlow.value = type
        _state.update { it.copy(mediaTypeFilter = type) }
    }

    fun retry() {
        viewModelScope.launch { executeSearch(queryFlow.value, filterFlow.value) }
    }

    private suspend fun executeSearch(query: String, filter: MediaType?) {
        _state.update { it.copy(loading = true, error = null, missingKey = false) }
        try {
            val hits = if (query.isBlank()) {
                titles.trending().let { list ->
                    if (filter == null) list else list.filter { it.mediaType == filter }
                }
            } else {
                titles.search(query.trim(), filter)
            }
            _state.update { it.copy(results = hits, loading = false) }
        } catch (_: MissingApiKeyException) {
            _state.update { it.copy(results = emptyList(), loading = false, missingKey = true) }
        } catch (e: Exception) {
            _state.update { it.copy(results = emptyList(), loading = false, error = e.message ?: "Search failed") }
        }
    }

    fun selectForAdd(hit: SearchHit, onReady: (String) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(preparingKey = hit.key, error = null) }
            runCatching {
                titles.ensure(hit.mediaType, hit.tmdbId)
                if (barcode != null) {
                    barcodeLookup.confirm(barcode, null, hit.key)
                }
            }.onSuccess {
                _state.update { it.copy(preparingKey = null) }
                onReady(hit.key)
            }.onFailure { e ->
                _state.update { it.copy(preparingKey = null, error = e.message ?: "Couldn't load title") }
            }
        }
    }

    fun openDetails(hit: SearchHit, onReady: (String) -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(preparingKey = hit.key, error = null) }
            runCatching { titles.ensure(hit.mediaType, hit.tmdbId) }
                .onSuccess {
                    _state.update { it.copy(preparingKey = null) }
                    onReady(hit.key)
                }
                .onFailure { e ->
                    _state.update { it.copy(preparingKey = null, error = e.message ?: "Couldn't load title") }
                }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    nav: NavHostController,
    vm: SearchViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val screenMargin = CinediscSpacing.screenMargin(rememberWindowWidthTier())

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = {
                    Text(
                        if (vm.status == ItemStatus.WISHLIST) "Add to Wishlist" else "Add to Library",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (vm.barcode != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = screenMargin, vertical = CinediscSpacing.xs),
                ) {
                    Row(
                        modifier = Modifier.padding(CinediscSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                    ) {
                        Icon(Icons.Default.QrCodeScanner, null)
                        Text(
                            "Linking barcode ${vm.barcode} — pick the matching movie or TV series",
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.query,
                onValueChange = vm::setQuery,
                placeholder = { Text("Search movies or TV series…") },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { vm.setQuery("") }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = screenMargin, vertical = CinediscSpacing.sm),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = screenMargin),
                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
            ) {
                FilterChip(
                    selected = state.mediaTypeFilter == null,
                    onClick = { vm.setMediaType(null) },
                    label = { Text("All") },
                )
                FilterChip(
                    selected = state.mediaTypeFilter == MediaType.MOVIE,
                    onClick = { vm.setMediaType(MediaType.MOVIE) },
                    label = { Text("Movies") },
                )
                FilterChip(
                    selected = state.mediaTypeFilter == MediaType.TV,
                    onClick = { vm.setMediaType(MediaType.TV) },
                    label = { Text("TV Series") },
                )
            }

            if (state.loading || state.preparingKey != null) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = CinediscSpacing.sm),
                )
            }

            when {
                state.missingKey -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Default.Key,
                            title = "TMDB API key needed",
                            message = "Add your free TMDB API key in Settings to search movies and TV series.",
                            actionLabel = "Open Settings",
                            onAction = { nav.navigate(Routes.SETTINGS) },
                        )
                    }
                }
                state.error != null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Outlined.Movie,
                            title = "Search error",
                            message = state.error.orEmpty(),
                            actionLabel = "Retry",
                            onAction = vm::retry,
                        )
                    }
                }
                !state.loading && state.results.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        EmptyState(
                            icon = Icons.Default.Search,
                            title = "No results",
                            message = if (state.query.isBlank()) "Type a movie or TV title to search." else "Nothing matched \"${state.query}\".",
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = screenMargin,
                            end = screenMargin,
                            top = CinediscSpacing.md,
                            bottom = CinediscSpacing.xl,
                        ),
                        verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                    ) {
                        if (state.query.isBlank()) {
                            item {
                                Text(
                                    "Trending this week",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        items(state.results, key = { it.key }) { hit ->
                            SearchResultCard(
                                hit = hit,
                                busy = state.preparingKey == hit.key,
                                onAdd = {
                                    vm.selectForAdd(hit) { key ->
                                        nav.navigate(Routes.newItem(key, vm.status, vm.prefill))
                                    }
                                },
                                onOpenDetails = {
                                    vm.openDetails(hit) { key -> nav.navigate(Routes.title(key)) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    hit: SearchHit,
    busy: Boolean,
    onAdd: () -> Unit,
    onOpenDetails: () -> Unit,
) {
    Card(
        onClick = onOpenDetails,
        shape = MaterialTheme.shapes.medium,
        border = cinediscCardBorder(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CinediscSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
        ) {
            PosterImage(
                path = hit.posterPath,
                contentDescription = hit.title,
                mediaType = hit.mediaType,
                modifier = Modifier.width(72.dp),
                corner = 8.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs)) {
                Text(
                    hit.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                ) {
                    Surface(
                        color = if (hit.mediaType == MediaType.TV) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        },
                        shape = MaterialTheme.shapes.extraSmall,
                    ) {
                        Text(
                            if (hit.mediaType == MediaType.TV) "TV" else "MOVIE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs),
                        )
                    }
                    hit.year?.let {
                        Text(it.toString(), style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    hit.rating?.takeIf { it > 0 }?.let { r ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, null, tint = RatingColors.imdb, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(CinediscSpacing.xxs))
                            Text("%.1f".format(r), style = MaterialTheme.typography.labelSmall.tabular())
                        }
                    }
                }
                hit.overview?.takeIf { it.isNotBlank() }?.let { ov ->
                    Text(
                        ov,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(CinediscSpacing.xxs))
                FilledTonalButton(
                    onClick = onAdd,
                    enabled = !busy,
                ) {
                    if (busy) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(CinediscSpacing.optical))
                        Text("Add copy")
                    }
                }
            }
        }
    }
}
