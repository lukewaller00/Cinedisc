package com.cinedisc.app.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cinedisc.app.data.local.DiscFormat
import com.cinedisc.app.data.local.MediaType
import com.cinedisc.app.ui.theme.CinediscSpacing
import com.cinedisc.app.ui.theme.tabular

private val ratingThresholds = listOf(6.0, 7.0, 7.5, 8.0, 8.5, 9.0)
private val rtThresholds = listOf(60, 75, 90)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectorPickerSheet(
    directorCounts: List<Pair<String, Int>>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(directorCounts, search) {
        if (search.isBlank()) directorCounts
        else directorCounts.filter { it.first.contains(search.trim(), ignoreCase = true) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = CinediscSpacing.xl)
                .padding(bottom = CinediscSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md),
        ) {
            SheetHeader(
                title = "Director / Creator",
                canReset = selected != null,
                onReset = {
                    onSelect(null)
                    onDismiss()
                },
            )
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search directors or creators…") },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = {
                    if (search.isNotEmpty()) {
                        IconButton(onClick = { search = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
            ) {
                items(filtered, key = { it.first }) { (name, count) ->
                    val isSelected = selected.equals(name, ignoreCase = true)
                    ListItem(
                        headlineContent = {
                            Text(name, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal)
                        },
                        trailingContent = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                            ) {
                                Text(
                                    "$count",
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (isSelected) Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        colors = ListItemDefaults.colors(
                            containerColor = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ),
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable {
                                onSelect(if (isSelected) null else name)
                                onDismiss()
                            },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenrePickerSheet(
    genreCounts: List<Pair<String, Int>>,
    selectedGenres: Set<String>,
    matchAll: Boolean,
    onToggleGenre: (String) -> Unit,
    onSetMatchAll: (Boolean) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = CinediscSpacing.xl)
                .padding(bottom = CinediscSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
        ) {
            SheetHeader(
                title = "Genre tags",
                canReset = selectedGenres.isNotEmpty(),
                onReset = onClear,
            )
            TaggedMatchChipsContent(
                tagCounts = genreCounts,
                selected = selectedGenres,
                matchAll = matchAll,
                onToggle = onToggleGenre,
                onSetMatchAll = onSetMatchAll,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomTagPickerSheet(
    tagCounts: List<Pair<String, Int>>,
    selectedTags: Set<String>,
    matchAll: Boolean,
    onToggleTag: (String) -> Unit,
    onSetMatchAll: (Boolean) -> Unit,
    onCreateTag: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showCreateDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = CinediscSpacing.xl)
                .padding(bottom = CinediscSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
        ) {
            SheetHeader(
                title = "Custom tags",
                canReset = selectedTags.isNotEmpty(),
                onReset = onClear,
            )
            if (tagCounts.isEmpty()) {
                Text(
                    "No custom tags yet. Create tags to group titles across your collection (e.g. Comfort Watch, Date Night, 4K Demo).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TaggedMatchChipsContent(
                tagCounts = tagCounts,
                selected = selectedTags,
                matchAll = matchAll,
                prefix = "#",
                onToggle = onToggleTag,
                onSetMatchAll = onSetMatchAll,
                trailingChip = {
                    AssistChip(
                        onClick = { showCreateDialog = true },
                        label = { Text("New tag") },
                        leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(16.dp)) },
                    )
                },
            )
        }
    }

    if (showCreateDialog) {
        ShelfNameDialog(
            title = "New custom tag",
            label = "Tag name",
            placeholder = "e.g. Comfort Watch, Date Night",
            confirmLabel = "Create",
            onConfirm = { name ->
                onCreateTag(name)
                showCreateDialog = false
            },
            onDismiss = { showCreateDialog = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RatingPickerSheet(
    minRating: Double?,
    minRtScore: Int?,
    certification: String?,
    certificationCounts: List<Pair<String, Int>>,
    onSetMinRating: (Double?) -> Unit,
    onSetMinRtScore: (Int?) -> Unit,
    onSetCertification: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = CinediscSpacing.xl)
                .padding(bottom = CinediscSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
        ) {
            SheetHeader(
                title = "Ratings & age rating",
                canReset = minRating != null || minRtScore != null || certification != null,
                onReset = {
                    onSetMinRating(null)
                    onSetMinRtScore(null)
                    onSetCertification(null)
                },
            )
            RatingChipsContent(
                minRating = minRating,
                minRtScore = minRtScore,
                certification = certification,
                certificationCounts = certificationCounts,
                onSetMinRating = onSetMinRating,
                onSetMinRtScore = onSetMinRtScore,
                onSetCertification = onSetCertification,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfPickerSheet(
    shelfNames: List<String>,
    selectedShelf: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = CinediscSpacing.xl)
                .padding(bottom = CinediscSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
        ) {
            SheetHeader(
                title = "Filter by shelf",
                canReset = selectedShelf != null,
                onReset = {
                    onSelect(null)
                    onDismiss()
                },
            )
            ShelfChipsContent(
                shelfNames = shelfNames,
                selectedShelf = selectedShelf,
                onSelect = { s ->
                    onSelect(s)
                    onDismiss()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DecadePickerSheet(
    decadeCounts: List<Pair<Int, Int>>,
    selectedDecade: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = CinediscSpacing.xl)
                .padding(bottom = CinediscSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
        ) {
            SheetHeader(
                title = "Release decade",
                canReset = selectedDecade != null,
                onReset = {
                    onSelect(null)
                    onDismiss()
                },
            )
            DecadeChipsContent(
                decadeCounts = decadeCounts,
                selectedDecade = selectedDecade,
                onSelect = { d ->
                    onSelect(d)
                    onDismiss()
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FullFilterSheet(
    state: LibraryUiState,
    vm: LibraryViewModel,
    includeShelves: Boolean,
    onOpenDirectorPicker: () -> Unit,
    onDismiss: () -> Unit,
) {
    val f = state.filters
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = CinediscSpacing.xl)
                .padding(bottom = CinediscSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.lg),
        ) {
            SheetHeader(
                title = "Filter collection",
                canReset = f.hasActiveFilters,
                onReset = vm::clearFilters,
            )

            Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                Text("Media type", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                    FilterChip(selected = f.mediaType == null, onClick = { vm.setMediaType(null) }, label = { Text("All") })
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
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                Text("Format", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                ) {
                    FilterChip(selected = f.format == null, onClick = { vm.setFormat(null) }, label = { Text("Any format") })
                    DiscFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = f.format == fmt,
                            onClick = { vm.setFormat(if (f.format == fmt) null else fmt) },
                            label = { Text(fmt.label) },
                        )
                    }
                }
            }

            if (includeShelves && (state.allShelfNames.isNotEmpty() || state.totalTitles > 0)) {
                Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                    Text("Shelf", style = MaterialTheme.typography.titleSmall)
                    ShelfChipsContent(
                        shelfNames = state.allShelfNames,
                        selectedShelf = f.shelf,
                        onSelect = vm::setShelf,
                    )
                }
            }

            if (state.directorCounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                    Text("Director / Creator", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(onClick = onOpenDirectorPicker, modifier = Modifier.weight(1f)) {
                            Text(f.director ?: "Choose director or creator…")
                        }
                        if (f.director != null) {
                            IconButton(onClick = { vm.setDirector(null) }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear director")
                            }
                        }
                    }
                }
            }

            if (state.genreCounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                    Text("Genre tags", style = MaterialTheme.typography.titleSmall)
                    TaggedMatchChipsContent(
                        tagCounts = state.genreCounts,
                        selected = f.genres,
                        matchAll = f.matchAllGenres,
                        onToggle = vm::toggleGenre,
                        onSetMatchAll = vm::setMatchAllGenres,
                    )
                }
            }

            if (state.customTagCounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                    Text("Custom tags", style = MaterialTheme.typography.titleSmall)
                    TaggedMatchChipsContent(
                        tagCounts = state.customTagCounts,
                        selected = f.customTags,
                        matchAll = f.matchAllCustomTags,
                        prefix = "#",
                        onToggle = vm::toggleCustomTag,
                        onSetMatchAll = vm::setMatchAllCustomTags,
                    )
                }
            }

            RatingChipsContent(
                minRating = f.minRating,
                minRtScore = f.minRtScore,
                certification = f.certification,
                certificationCounts = state.certificationCounts,
                onSetMinRating = vm::setMinRating,
                onSetMinRtScore = vm::setMinRtScore,
                onSetCertification = vm::setCertification,
            )

            if (state.decadeCounts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                    Text("Release decade", style = MaterialTheme.typography.titleSmall)
                    DecadeChipsContent(
                        decadeCounts = state.decadeCounts,
                        selectedDecade = f.decade,
                        onSelect = vm::setDecade,
                    )
                }
            }
            Spacer(Modifier.height(CinediscSpacing.sm))
        }
    }
}

@Composable
private fun SheetHeader(title: String, canReset: Boolean, onReset: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        if (canReset) {
            TextButton(onClick = onReset) { Text("Clear") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaggedMatchChipsContent(
    tagCounts: List<Pair<String, Int>>,
    selected: Set<String>,
    matchAll: Boolean,
    prefix: String = "",
    onToggle: (String) -> Unit,
    onSetMatchAll: (Boolean) -> Unit,
    trailingChip: (@Composable () -> Unit)? = null,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md)) {
        if (tagCounts.isNotEmpty()) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(false to "Match ANY tag", true to "Match ALL tags").forEachIndexed { idx, (all, label) ->
                    SegmentedButton(
                        selected = matchAll == all,
                        onClick = { onSetMatchAll(all) },
                        shape = SegmentedButtonDefaults.itemShape(idx, 2),
                    ) { Text(label) }
                }
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
        ) {
            tagCounts.forEach { (tag, count) ->
                FilterChip(
                    selected = tag in selected,
                    onClick = { onToggle(tag) },
                    label = { Text("$prefix$tag ($count)", style = MaterialTheme.typography.labelLarge.tabular()) },
                )
            }
            trailingChip?.invoke()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RatingChipsContent(
    minRating: Double?,
    minRtScore: Int?,
    certification: String?,
    certificationCounts: List<Pair<String, Int>>,
    onSetMinRating: (Double?) -> Unit,
    onSetMinRtScore: (Int?) -> Unit,
    onSetCertification: (String?) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
            Text("Minimum IMDb / TMDB rating", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
            ) {
                FilterChip(selected = minRating == null, onClick = { onSetMinRating(null) }, label = { Text("Any") })
                ratingThresholds.forEach { threshold ->
                    FilterChip(
                        selected = minRating == threshold,
                        onClick = { onSetMinRating(if (minRating == threshold) null else threshold) },
                        label = { Text("★ $threshold+", style = MaterialTheme.typography.labelLarge.tabular()) },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
            Text("Rotten Tomatoes score", style = MaterialTheme.typography.titleSmall)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
            ) {
                FilterChip(selected = minRtScore == null, onClick = { onSetMinRtScore(null) }, label = { Text("Any") })
                rtThresholds.forEach { rt ->
                    FilterChip(
                        selected = minRtScore == rt,
                        onClick = { onSetMinRtScore(if (minRtScore == rt) null else rt) },
                        label = { Text("$rt%+", style = MaterialTheme.typography.labelLarge.tabular()) },
                    )
                }
            }
        }

        if (certificationCounts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(CinediscSpacing.sm)) {
                Text("Age rating / certification", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
                ) {
                    FilterChip(selected = certification == null, onClick = { onSetCertification(null) }, label = { Text("Any") })
                    certificationCounts.forEach { (cert, count) ->
                        FilterChip(
                            selected = certification.equals(cert, ignoreCase = true),
                            onClick = { onSetCertification(if (certification.equals(cert, true)) null else cert) },
                            label = { Text("$cert ($count)", style = MaterialTheme.typography.labelLarge.tabular()) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShelfChipsContent(
    shelfNames: List<String>,
    selectedShelf: String?,
    onSelect: (String?) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
    ) {
        FilterChip(selected = selectedShelf == null, onClick = { onSelect(null) }, label = { Text("All shelves") })
        FilterChip(
            selected = selectedShelf == LibraryFilters.UNSHELVED,
            onClick = { onSelect(if (selectedShelf == LibraryFilters.UNSHELVED) null else LibraryFilters.UNSHELVED) },
            label = { Text("Unshelved") },
        )
        shelfNames.forEach { name ->
            FilterChip(
                selected = selectedShelf == name,
                onClick = { onSelect(if (selectedShelf == name) null else name) },
                label = { Text(name) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DecadeChipsContent(
    decadeCounts: List<Pair<Int, Int>>,
    selectedDecade: Int?,
    onSelect: (Int?) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(CinediscSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(CinediscSpacing.xs),
    ) {
        FilterChip(selected = selectedDecade == null, onClick = { onSelect(null) }, label = { Text("Any decade") })
        decadeCounts.forEach { (decade, count) ->
            FilterChip(
                selected = selectedDecade == decade,
                onClick = { onSelect(if (selectedDecade == decade) null else decade) },
                label = { Text("${decade}s ($count)", style = MaterialTheme.typography.labelLarge.tabular()) },
            )
        }
    }
}
