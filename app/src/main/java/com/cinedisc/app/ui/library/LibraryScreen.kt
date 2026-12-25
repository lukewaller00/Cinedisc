package com.cinedisc.app.ui.library

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FilterAltOff
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.cinedisc.app.data.local.CollectionItemEntity
import com.cinedisc.app.data.local.DiscFormat
import com.cinedisc.app.data.local.ItemStatus
import com.cinedisc.app.data.local.MediaType
import com.cinedisc.app.data.local.TitleWithItems
import com.cinedisc.app.data.settings.LibraryViewMode
import com.cinedisc.app.domain.formatSeasons
import com.cinedisc.app.ui.components.EmptyState
import com.cinedisc.app.ui.components.Fmt
import com.cinedisc.app.ui.components.FormatBadge
import com.cinedisc.app.ui.components.PosterImage
import com.cinedisc.app.ui.components.cinediscCardBorder
import com.cinedisc.app.ui.navigation.Routes
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.RatingColors
import com.cinedisc.app.ui.theme.rememberWindowWidthTier
import com.cinedisc.app.ui.theme.tabular

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    nav: NavHostController,
    status: ItemStatus,
    vm: LibraryViewModel = hiltViewModel(),
) {
    LaunchedEffect(status) { vm.init(status) }
    val state by vm.state.collectAsStateWithLifecycle()
    val widthTier = rememberWindowWidthTier()
    val screenMargin = CinediscSpacing.screenMargin(widthTier)

    var showSearch by rememberSaveable { mutableStateOf(false) }
    var showSortMenu by remember { mutableStateOf(false) }
    var showFullFilterSheet by remember { mutableStateOf(false) }
    var showDirectorSheet by remember { mutableStateOf(false) }
    var showGenreSheet by remember { mutableStateOf(false) }
    var showCustomTagSheet by remember { mutableStateOf(false) }
    var showRatingSheet by remember { mutableStateOf(false) }
    var showShelfFilterSheet by remember { mutableStateOf(false) }
    var showDecadeSheet by remember { mutableStateOf(false) }

    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var renameGroupTarget by remember { mutableStateOf<String?>(null) }
    var deleteGroupTarget by remember { mutableStateOf<String?>(null) }
    var assignGroupTarget by remember { mutableStateOf<String?>(null) }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    val shelfListState = rememberLazyListState()

    val f = state.filters
    val isLibrary = status == ItemStatus.OWNED
    val effectiveViewMode = when {
        isLibrary -> state.viewMode
        state.viewMode == LibraryViewMode.LIST -> LibraryViewMode.LIST
        else -> LibraryViewMode.GRID
    }
    val fabExpanded by remember(effectiveViewMode) {
        derivedStateOf {
            when (effectiveViewMode) {
                LibraryViewMode.GRID -> gridState.firstVisibleItemIndex == 0
                LibraryViewMode.LIST -> listState.firstVisibleItemIndex == 0
                LibraryViewMode.SHELVES -> shelfListState.firstVisibleItemIndex == 0
            }
        }
    }
    val titleText = if (isLibrary) "Library" else "Wishlist"

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                title = {
                    Column {
                        Text(titleText, style = MaterialTheme.typography.titleLarge)
                        if (state.totalTitles > 0) {
                            val shownSuffix = if (f.hasActiveFilters || f.query.isNotBlank()) {
                                " · ${state.entries.size} shown"
                            } else {
                                ""
                            }
                            Text(
                                "${state.totalTitles} titles · ${state.totalCopies} copies$shownSuffix",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = {
                        showSearch = !showSearch
                        if (!showSearch && f.query.isNotEmpty()) vm.setQuery("")
                    }) {
                        Icon(if (showSearch) Icons.Default.Close else Icons.Default.Search, contentDescription = "Search")
                    }
                    IconButton(onClick = { showFullFilterSheet = true }) {
                        BadgedBox(badge = {
                            if (f.hasActiveFilters) {
                                Badge { Text("${f.activeFilterCount}", style = MaterialTheme.typography.labelSmall.tabular()) }
                            }
                        }) {
                            Icon(Icons.Default.FilterList, contentDescription = "Filters")
                        }
                    }
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sort")
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            val sortOptions = if (isLibrary) SortOrder.entries else SortOrder.entries.filter { it != SortOrder.SHELF }
                            sortOptions.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    leadingIcon = { if (f.sort == order) Icon(Icons.Default.Check, null) },
                                    onClick = {
                                        vm.setSort(order)
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                    if (!isLibrary) {
                        IconButton(onClick = {
                            vm.setViewMode(
                                if (effectiveViewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID,
                            )
                        }) {
                            Icon(
                                if (effectiveViewMode == LibraryViewMode.GRID) Icons.AutoMirrored.Outlined.ViewList else Icons.Default.GridView,
                                contentDescription = "Toggle layout",
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { nav.navigate(Routes.search(status)) },
                expanded = fabExpanded,
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("Add title") },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AnimatedVisibility(visible = showSearch) {
                OutlinedTextField(
                    value = f.query,
                    onValueChange = vm::setQuery,
                    placeholder = {
                        Text(
                            if (isLibrary) "Search title, director, genre, shelf, edition…"
                            else "Search title, director, genre, edition…",
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (f.query.isNotEmpty()) {
                            IconButton(onClick = { vm.setQuery("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = screenMargin, vertical = CinediscSpacing.xs),
                )
            }

            if (isLibrary && (state.totalTitles > 0 || state.allShelfNames.isNotEmpty())) {
                ViewModeBar(
                    selected = effectiveViewMode,
                    onSelect = vm::setViewMode,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = screenMargin, vertical = CinediscSpacing.sm),
                )
            }

            if (state.totalTitles > 0) {
                QuickFilterStrip(
                    state = state,
                    vm = vm,
                    horizontalPadding = screenMargin,
                    includeShelves = isLibrary,
                    onOpenDirectorSheet = { showDirectorSheet = true },
                    onOpenGenreSheet = { showGenreSheet = true },
                    onOpenCustomTagSheet = { showCustomTagSheet = true },
                    onOpenRatingSheet = { showRatingSheet = true },
                    onOpenShelfSheet = { showShelfFilterSheet = true },
                    onOpenDecadeSheet = { showDecadeSheet = true },
                )
            }

            when {
                state.loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                state.totalTitles == 0 && (!isLibrary || state.allShelfNames.isEmpty()) -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            EmptyState(
                                icon = if (status == ItemStatus.OWNED) Icons.Outlined.VideoLibrary else Icons.Outlined.FavoriteBorder,
                                title = if (status == ItemStatus.OWNED) "Your library is empty" else "Your wishlist is empty",
                                message = if (status == ItemStatus.OWNED) {
                                    "Scan a DVD or Blu-ray barcode, or search TMDB to start building your collection."
                                } else {
                                    "Save movies and TV series you plan to buy later."
                                },
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md)) {
                                Button(onClick = { nav.navigate(Routes.SCAN) }) {
                                    Icon(Icons.Default.QrCodeScanner, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(CinediscSpacing.sm))
                                    Text("Scan barcode")
                                }
                                OutlinedButton(onClick = { nav.navigate(Routes.search(status)) }) {
                                    Icon(Icons.Default.Search, null, Modifier.size(18.dp))
                                    Spacer(Modifier.width(CinediscSpacing.sm))
                                    Text("Search TMDB")
                                }
                            }
                        }
                    }
                }
                effectiveViewMode == LibraryViewMode.SHELVES -> {
                    val activeSections = if (state.groupMode == ShelfGroupMode.TAGS) state.tagSections else state.shelfSections
                    if (activeSections.isEmpty() && (f.hasActiveFilters || f.query.isNotBlank())) {
                        NoMatchesEmptyState(
                            onClear = {
                                vm.clearFilters()
                                vm.setQuery("")
                            },
                        )
                    } else {
                        BookshelfView(
                            state = state,
                            status = status,
                            listState = shelfListState,
                            screenMargin = screenMargin,
                            onSetGroupMode = vm::setGroupMode,
                            onCreateGroup = { showCreateGroupDialog = true },
                            onOpenTitle = { key -> nav.navigate(Routes.title(key)) },
                            onViewAllInGroup = { section ->
                                if (state.groupMode == ShelfGroupMode.TAGS) {
                                    vm.setSingleCustomTag(section.name)
                                } else {
                                    vm.setShelf(if (section.isUnshelved) LibraryFilters.UNSHELVED else section.name)
                                }
                                vm.setViewMode(LibraryViewMode.GRID)
                            },
                            onAssignTitles = { groupName -> assignGroupTarget = groupName },
                            onRenameGroup = { groupName -> renameGroupTarget = groupName },
                            onMoveShelf = vm::moveShelf,
                            onDeleteGroup = { groupName -> deleteGroupTarget = groupName },
                        )
                    }
                }
                state.entries.isEmpty() -> {
                    NoMatchesEmptyState(
                        onClear = {
                            vm.clearFilters()
                            vm.setQuery("")
                        },
                    )
                }
                effectiveViewMode == LibraryViewMode.GRID -> {
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Adaptive(CinediscSpacing.gridMinCell(widthTier)),
                        contentPadding = PaddingValues(
                            start = screenMargin,
                            end = screenMargin,
                            top = CinediscSpacing.sm,
                            bottom = CinediscSpacing.bottomClearance,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.entries, key = { it.title.key }) { twi ->
                            LibraryGridItem(
                                twi = twi,
                                status = status,
                                onClick = { nav.navigate(Routes.title(twi.title.key)) },
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(
                            start = screenMargin,
                            end = screenMargin,
                            top = CinediscSpacing.sm,
                            bottom = CinediscSpacing.bottomClearance,
                        ),
                        verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(state.entries, key = { it.title.key }) { twi ->
                            LibraryListItem(
                                twi = twi,
                                status = status,
                                onClick = { nav.navigate(Routes.title(twi.title.key)) },
                                onMarkOwned = { id -> vm.markOwned(id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFullFilterSheet) {
        FullFilterSheet(
            state = state,
            vm = vm,
            includeShelves = isLibrary,
            onOpenDirectorPicker = {
                showFullFilterSheet = false
                showDirectorSheet = true
            },
            onDismiss = { showFullFilterSheet = false },
        )
    }

    if (showDirectorSheet) {
        DirectorPickerSheet(
            directorCounts = state.directorCounts,
            selected = f.director,
            onSelect = vm::setDirector,
            onDismiss = { showDirectorSheet = false },
        )
    }

    if (showGenreSheet) {
        GenrePickerSheet(
            genreCounts = state.genreCounts,
            selectedGenres = f.genres,
            matchAll = f.matchAllGenres,
            onToggleGenre = vm::toggleGenre,
            onSetMatchAll = vm::setMatchAllGenres,
            onClear = vm::clearGenres,
            onDismiss = { showGenreSheet = false },
        )
    }

    if (showCustomTagSheet) {
        CustomTagPickerSheet(
            tagCounts = state.customTagCounts,
            selectedTags = f.customTags,
            matchAll = f.matchAllCustomTags,
            onToggleTag = vm::toggleCustomTag,
            onSetMatchAll = vm::setMatchAllCustomTags,
            onCreateTag = vm::createTag,
            onClear = vm::clearCustomTags,
            onDismiss = { showCustomTagSheet = false },
        )
    }

    if (showRatingSheet) {
        RatingPickerSheet(
            minRating = f.minRating,
            minRtScore = f.minRtScore,
            certification = f.certification,
            certificationCounts = state.certificationCounts,
            onSetMinRating = vm::setMinRating,
            onSetMinRtScore = vm::setMinRtScore,
            onSetCertification = vm::setCertification,
            onDismiss = { showRatingSheet = false },
        )
    }

    if (showShelfFilterSheet) {
        ShelfPickerSheet(
            shelfNames = state.allShelfNames,
            selectedShelf = f.shelf,
            onSelect = vm::setShelf,
            onDismiss = { showShelfFilterSheet = false },
        )
    }

    if (showDecadeSheet) {
        DecadePickerSheet(
            decadeCounts = state.decadeCounts,
            selectedDecade = f.decade,
            onSelect = vm::setDecade,
            onDismiss = { showDecadeSheet = false },
        )
    }

    if (showCreateGroupDialog) {
        val isTags = state.groupMode == ShelfGroupMode.TAGS
        ShelfNameDialog(
            title = if (isTags) "Create custom tag" else "Create shelf",
            label = if (isTags) "Tag name" else "Shelf name",
            placeholder = if (isTags) "e.g. Comfort Watch, Date Night" else "e.g. Living Room Shelf A",
            confirmLabel = "Create",
            onConfirm = { name ->
                if (isTags) vm.createTag(name) else vm.createShelf(name)
                showCreateGroupDialog = false
            },
            onDismiss = { showCreateGroupDialog = false },
        )
    }

    renameGroupTarget?.let { oldName ->
        val isTags = state.groupMode == ShelfGroupMode.TAGS
        ShelfNameDialog(
            title = if (isTags) "Rename tag" else "Rename shelf",
            initialName = oldName,
            label = if (isTags) "Tag name" else "Shelf name",
            placeholder = if (isTags) "e.g. Comfort Watch" else "e.g. Living Room Shelf A",
            confirmLabel = "Rename",
            onConfirm = { newName ->
                if (isTags) vm.renameTag(oldName, newName) else vm.renameShelf(oldName, newName)
                renameGroupTarget = null
            },
            onDismiss = { renameGroupTarget = null },
        )
    }

    deleteGroupTarget?.let { groupName ->
        val isTags = state.groupMode == ShelfGroupMode.TAGS
        AlertDialog(
            onDismissRequest = { deleteGroupTarget = null },
            title = { Text("Delete \"$groupName\"?") },
            text = {
                Text(
                    if (isTags) {
                        "This tag will be removed from all titles. Your movies and TV series won't be deleted."
                    } else {
                        "The shelf will be removed and its discs will move to Unshelved. Your movies and TV series won't be deleted."
                    },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (isTags) vm.deleteTag(groupName) else vm.deleteShelf(groupName)
                    deleteGroupTarget = null
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { deleteGroupTarget = null }) { Text("Cancel") }
            },
        )
    }

    assignGroupTarget?.let { groupName ->
        val isTags = state.groupMode == ShelfGroupMode.TAGS
        AssignGroupTitlesSheet(
            sheetTitle = if (isTags) "Titles tagged #$groupName" else "Titles on \"$groupName\"",
            allTitles = state.allTitles,
            status = status,
            isSelectedInitially = { twi ->
                val items = if (status == ItemStatus.OWNED) twi.owned else twi.wishlist
                if (isTags) items.any { groupName in it.tagList }
                else items.any { it.location?.trim() == groupName }
            },
            secondaryHint = { twi ->
                val items = if (status == ItemStatus.OWNED) twi.owned else twi.wishlist
                if (isTags) {
                    val others = items.flatMap { it.tagList }.distinct().filter { it != groupName }
                    others.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" }
                } else {
                    val others = items.mapNotNull { it.location?.trim()?.takeIf(String::isNotEmpty) }.distinct().filter { it != groupName }
                    others.takeIf { it.isNotEmpty() }?.let { "On: ${it.joinToString(", ")}" }
                }
            },
            onSave = { selectedKeys ->
                if (isTags) vm.assignTitlesToTag(groupName, selectedKeys)
                else vm.assignTitlesToShelf(groupName, selectedKeys)
            },
            onDismiss = { assignGroupTarget = null },
        )
    }
}

@Composable
private fun ViewModeBar(
    selected: LibraryViewMode,
    onSelect: (LibraryViewMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        Triple(LibraryViewMode.GRID, "Grid", Icons.Default.GridView),
        Triple(LibraryViewMode.LIST, "List", Icons.AutoMirrored.Outlined.ViewList),
        Triple(LibraryViewMode.SHELVES, "Shelves", Icons.Outlined.ViewAgenda),
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        options.forEachIndexed { idx, (mode, label, icon) ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(idx, options.size),
                icon = { Icon(icon, null, Modifier.size(16.dp)) },
            ) {
                Text(label, maxLines = 1)
            }
        }
    }
}

@Composable
private fun QuickFilterStrip(
    state: LibraryUiState,
    vm: LibraryViewModel,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    includeShelves: Boolean,
    onOpenDirectorSheet: () -> Unit,
    onOpenGenreSheet: () -> Unit,
    onOpenCustomTagSheet: () -> Unit,
    onOpenRatingSheet: () -> Unit,
    onOpenShelfSheet: () -> Unit,
    onOpenDecadeSheet: () -> Unit,
) {
    val f = state.filters
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = horizontalPadding, vertical = CinediscSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (f.hasActiveFilters) {
            AssistChip(
                onClick = vm::clearFilters,
                label = { Text("Clear (${f.activeFilterCount})") },
                leadingIcon = { Icon(Icons.Default.Close, null, Modifier.size(16.dp)) },
            )
        }

        if (state.directorCounts.isNotEmpty()) {
            FilterChip(
                selected = f.director != null,
                onClick = onOpenDirectorSheet,
                label = { Text(f.director?.let { "Dir: $it" } ?: "Director") },
            )
        }

        if (state.genreCounts.isNotEmpty()) {
            val genreLabel = when (f.genres.size) {
                0 -> "Genre"
                1 -> f.genres.first()
                else -> "Genres (${f.genres.size})"
            }
            FilterChip(
                selected = f.genres.isNotEmpty(),
                onClick = onOpenGenreSheet,
                label = { Text(genreLabel) },
            )
        }

        val customTagLabel = when (f.customTags.size) {
            0 -> "Tags"
            1 -> "#${f.customTags.first()}"
            else -> "Tags (${f.customTags.size})"
        }
        FilterChip(
            selected = f.customTags.isNotEmpty(),
            onClick = onOpenCustomTagSheet,
            label = { Text(customTagLabel) },
        )

        val ratingActive = f.minRating != null || f.minRtScore != null || f.certification != null
        val ratingLabel = buildList {
            f.minRating?.let { add("★$it+") }
            f.minRtScore?.let { add("$it%+") }
            f.certification?.let { add(it) }
        }.joinToString(" · ").ifEmpty { "Rating" }
        FilterChip(
            selected = ratingActive,
            onClick = onOpenRatingSheet,
            label = { Text(ratingLabel) },
        )

        if (includeShelves) {
            val shelfLabel = when (f.shelf) {
                null -> "Shelf"
                LibraryFilters.UNSHELVED -> "Unshelved"
                else -> "Shelf: ${f.shelf}"
            }
            FilterChip(
                selected = f.shelf != null,
                onClick = onOpenShelfSheet,
                label = { Text(shelfLabel) },
            )
        }

        if (state.decadeCounts.isNotEmpty()) {
            FilterChip(
                selected = f.decade != null,
                onClick = onOpenDecadeSheet,
                label = { Text(f.decade?.let { "${it}s" } ?: "Decade") },
            )
        }

        FilterChip(
            selected = f.mediaType == MediaType.MOVIE,
            onClick = { vm.setMediaType(if (f.mediaType == MediaType.MOVIE) null else MediaType.MOVIE) },
            label = { Text("Movies") },
        )
        FilterChip(
            selected = f.mediaType == MediaType.TV,
            onClick = { vm.setMediaType(if (f.mediaType == MediaType.TV) null else MediaType.TV) },
            label = { Text("TV Series") },
        )
        DiscFormat.entries.forEach { fmt ->
            FilterChip(
                selected = f.format == fmt,
                onClick = { vm.setFormat(if (f.format == fmt) null else fmt) },
                label = { Text(fmt.label) },
            )
        }
    }
}

@Composable
private fun NoMatchesEmptyState(onClear: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        EmptyState(
            icon = Icons.Outlined.FilterAltOff,
            title = "No matching titles",
            message = "Try adjusting your search query or filters.",
            actionLabel = "Clear filters",
            onAction = onClear,
        )
    }
}

@Composable
private fun LibraryGridItem(
    twi: TitleWithItems,
    status: ItemStatus,
    onClick: () -> Unit,
) {
    val copies = if (status == ItemStatus.OWNED) twi.owned else twi.wishlist
    val primary = copies.firstOrNull()
    val seasonSummary = remember(copies, twi.title.mediaType) {
        if (twi.title.mediaType != MediaType.TV) ""
        else summarizeCopiesSeasons(copies)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
    ) {
        Box {
            PosterImage(
                path = twi.title.posterPath,
                contentDescription = twi.title.title,
                mediaType = twi.title.mediaType,
                modifier = Modifier.fillMaxWidth(),
                corner = 12.dp,
            )
            if (primary != null) {
                FormatBadge(
                    format = primary.format,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(CinediscSpacing.sm),
                )
            }
            if (copies.size > 1) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(CinediscSpacing.sm),
                ) {
                    Text(
                        "×${copies.size}",
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs),
                    )
                }
            }
            if (seasonSummary.isNotBlank()) {
                Surface(
                    color = Color.Black.copy(alpha = 0.72f),
                    contentColor = Color.White,
                    shape = MaterialTheme.shapes.extraSmall,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(CinediscSpacing.sm),
                ) {
                    Text(
                        seasonSummary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs),
                    )
                }
            }
        }
        Spacer(Modifier.height(CinediscSpacing.sm))
        Text(
            twi.title.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val rating = twi.title.imdbRating
        val metaPrefix = buildList {
            twi.title.year?.let { add(it.toString()) }
            if (twi.title.mediaType == MediaType.TV) add("TV")
        }.joinToString(" · ")
        if (metaPrefix.isNotEmpty() || rating != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
            ) {
                if (metaPrefix.isNotEmpty()) {
                    Text(
                        metaPrefix,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (rating != null) {
                    if (metaPrefix.isNotEmpty()) {
                        Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.Star, null, tint = RatingColors.imdb, modifier = Modifier.size(12.dp))
                    Text(
                        "%.1f".format(rating),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryListItem(
    twi: TitleWithItems,
    status: ItemStatus,
    onClick: () -> Unit,
    onMarkOwned: (String) -> Unit,
) {
    val t = twi.title
    val copies = if (status == ItemStatus.OWNED) twi.owned else twi.wishlist

    Card(
        onClick = onClick,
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
                path = t.posterPath,
                contentDescription = t.title,
                mediaType = t.mediaType,
                modifier = Modifier.width(72.dp),
                corner = 8.dp,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs)) {
                Text(
                    t.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildList {
                    t.year?.let { add(it.toString()) }
                    add(if (t.mediaType == MediaType.TV) "TV Series" else "Movie")
                    if (t.mediaType == MediaType.TV && t.seasonCount != null) {
                        add("${t.seasonCount} seasons")
                    } else {
                        Fmt.runtime(t.runtime).takeIf { it.isNotEmpty() }?.let { add(it) }
                    }
                    t.certification?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.joinToString(" · ")
                Text(sub, style = MaterialTheme.typography.bodySmall.tabular(), color = MaterialTheme.colorScheme.onSurfaceVariant)

                t.directors?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.optical),
                    verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                ) {
                    copies.distinctBy { it.format }.forEach { FormatBadge(it.format) }
                    if (t.mediaType == MediaType.TV) {
                        val s = summarizeCopiesSeasons(copies)
                        if (s.isNotBlank()) {
                            Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.extraSmall) {
                                Text(s, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs))
                            }
                        }
                    }
                    if (status == ItemStatus.OWNED) {
                        copies.mapNotNull { it.location?.trim()?.takeIf(String::isNotBlank) }.distinct().take(2).forEach { shelf ->
                            Surface(color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer, shape = MaterialTheme.shapes.extraSmall) {
                                Text(shelf, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs))
                            }
                        }
                    }
                    copies.flatMap { it.tagList }.distinct().take(2).forEach { tag ->
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.extraSmall) {
                            Text("#$tag", style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs))
                        }
                    }
                    copies.mapNotNull { it.edition?.takeIf(String::isNotBlank) }.distinct().take(2).forEach { ed ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.extraSmall) {
                            Text(
                                ed,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = CinediscSpacing.optical, vertical = CinediscSpacing.xxs),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        t.imdbRating?.let {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Star, null, tint = RatingColors.imdb, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(CinediscSpacing.xs))
                                Text("IMDb ${"%.1f".format(it)}", style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.Medium)
                            }
                        }
                        t.tmdbRating?.let {
                            Text(
                                "TMDB ${"%.1f".format(it)}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (status == ItemStatus.WISHLIST && copies.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = { onMarkOwned(copies.first().id) },
                            contentPadding = PaddingValues(horizontal = CinediscSpacing.lg, vertical = CinediscSpacing.sm),
                        ) {
                            Icon(Icons.Default.Check, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(CinediscSpacing.xs))
                            Text("Bought", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

private fun summarizeCopiesSeasons(copies: List<CollectionItemEntity>): String {
    if (copies.any { it.completeSeries }) return "Complete Series"
    val allSeasons = copies.flatMap { it.seasonNumbers }.distinct().sorted()
    return formatSeasons(allSeasons, complete = false)
}
