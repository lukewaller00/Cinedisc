package com.collector.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.MediaType
import com.collector.app.data.local.TitleWithItems
import com.collector.app.ui.components.FormatBadge
import com.collector.app.ui.components.PosterImage

@Composable
fun BookshelfView(
    state: LibraryUiState,
    status: ItemStatus,
    onSetGroupMode: (ShelfGroupMode) -> Unit,
    onCreateGroup: () -> Unit,
    onOpenTitle: (String) -> Unit,
    onViewAllInGroup: (ShelfSection) -> Unit,
    onAssignTitles: (String) -> Unit,
    onRenameGroup: (String) -> Unit,
    onMoveShelf: (String, Int) -> Unit,
    onDeleteGroup: (String) -> Unit,
) {
    val isTagsMode = state.groupMode == ShelfGroupMode.TAGS
    val sections = if (isTagsMode) state.tagSections else state.shelfSections
    val customNames = if (isTagsMode) state.allTagNames else state.allShelfNames
    val managedNames = remember(sections) {
        sections.filter { it.isManaged }.map { it.name }
    }

    LazyColumn(
        contentPadding = PaddingValues(top = 6.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        ShelfGroupMode.SHELVES to "Physical Shelves",
                        ShelfGroupMode.TAGS to "Custom Tags",
                    ).forEachIndexed { idx, (mode, label) ->
                        SegmentedButton(
                            selected = state.groupMode == mode,
                            onClick = { onSetGroupMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(idx, 2),
                        ) { Text(label) }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val customCount = customNames.size
                    val unitSingular = if (isTagsMode) "custom tag" else "custom shelf"
                    val unitPlural = if (isTagsMode) "custom tags" else "custom shelves"
                    Text(
                        if (customCount == 0) "No $unitPlural yet" else "$customCount ${if (customCount == 1) unitSingular else unitPlural}",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(
                        onClick = onCreateGroup,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isTagsMode) "New tag" else "New shelf")
                    }
                }
            }
        }

        if (customNames.isEmpty() && !state.filters.hasActiveFilters) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            if (isTagsMode) "Group discs with custom tags" else "Organise shelves like your physical setup",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            if (isTagsMode) {
                                "Create custom tags like \"Comfort Watch\", \"Date Night\", or \"4K Demo\" to group movies and shows however you like."
                            } else {
                                "Create shelves for rooms, bookcases, or custom categories (e.g. Living Room Top, SteelBooks, Horror Rack) and group discs into rows."
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        OutlinedButton(onClick = onCreateGroup) {
                            Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (isTagsMode) "Create first tag" else "Create first shelf")
                        }
                    }
                }
            }
        }

        items(sections, key = { (if (it.isUnshelved) "__unassigned__" else it.name) }) { section ->
            val managedIdx = managedNames.indexOf(section.name)
            ShelfRow(
                section = section,
                isTagsMode = isTagsMode,
                status = status,
                canMoveUp = !isTagsMode && section.isManaged && managedIdx > 0,
                canMoveDown = !isTagsMode && section.isManaged && managedIdx in 0 until managedNames.lastIndex,
                onOpenTitle = onOpenTitle,
                onViewAll = { onViewAllInGroup(section) },
                onAssignTitles = { onAssignTitles(section.name) },
                onRename = { onRenameGroup(section.name) },
                onMoveUp = { onMoveShelf(section.name, -1) },
                onMoveDown = { onMoveShelf(section.name, 1) },
                onDelete = { onDeleteGroup(section.name) },
            )
        }
    }
}

@Composable
private fun ShelfRow(
    section: ShelfSection,
    isTagsMode: Boolean,
    status: ItemStatus,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onOpenTitle: (String) -> Unit,
    onViewAll: () -> Unit,
    onAssignTitles: () -> Unit,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = when {
                    section.isUnshelved -> Icons.Outlined.Inventory2
                    isTagsMode -> Icons.AutoMirrored.Outlined.Label
                    else -> Icons.Outlined.CollectionsBookmark
                },
                contentDescription = null,
                tint = if (section.isUnshelved) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Text(
                if (!section.isUnshelved && isTagsMode) "#${section.name}" else section.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
            ) {
                Text(
                    "${section.entries.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            if (!section.isUnshelved) {
                TextButton(
                    onClick = onAssignTitles,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(2.dp))
                    Text("Titles", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (section.entries.isNotEmpty() && !(section.isUnshelved && isTagsMode)) {
                TextButton(
                    onClick = onViewAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Text("View all", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (section.isManaged) {
                Box {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Rename") },
                            leadingIcon = { Icon(Icons.Default.Edit, null) },
                            onClick = { showMenu = false; onRename() },
                        )
                        if (canMoveUp) {
                            DropdownMenuItem(
                                text = { Text("Move up") },
                                leadingIcon = { Icon(Icons.Default.ArrowUpward, null) },
                                onClick = { showMenu = false; onMoveUp() },
                            )
                        }
                        if (canMoveDown) {
                            DropdownMenuItem(
                                text = { Text("Move down") },
                                leadingIcon = { Icon(Icons.Default.ArrowDownward, null) },
                                onClick = { showMenu = false; onMoveDown() },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(if (isTagsMode) "Delete tag" else "Delete shelf") },
                            leadingIcon = { Icon(Icons.Default.Delete, null) },
                            onClick = { showMenu = false; onDelete() },
                        )
                    }
                }
            }
        }

        if (section.entries.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (isTagsMode) "No titles with this tag yet" else "Empty shelf",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = onAssignTitles) {
                        Icon(Icons.Default.Add, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add titles")
                    }
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(section.entries, key = { "${section.name}:${it.title.key}" }) { twi ->
                    BookshelfPosterTile(
                        twi = twi,
                        status = status,
                        onClick = { onOpenTitle(twi.title.key) },
                    )
                }
            }
        }

        // Visual bookshelf plank ledge beneath the row of discs.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(top = 6.dp)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.surfaceContainerHighest,
                            MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ),
                ),
        )
    }
}

@Composable
private fun BookshelfPosterTile(
    twi: TitleWithItems,
    status: ItemStatus,
    onClick: () -> Unit,
) {
    val copies = if (status == ItemStatus.OWNED) twi.owned else twi.wishlist
    val primary = copies.firstOrNull()

    Column(
        modifier = Modifier
            .width(94.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
    ) {
        Box {
            PosterImage(
                path = twi.title.posterPath,
                contentDescription = twi.title.title,
                mediaType = twi.title.mediaType,
                size = "w185",
                modifier = Modifier.fillMaxWidth(),
                corner = 8.dp,
            )
            if (primary != null) {
                FormatBadge(
                    format = primary.format,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                )
            }
            if (copies.size > 1) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    shape = RoundedCornerShape(4.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp),
                ) {
                    Text(
                        "×${copies.size}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            twi.title.title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        twi.title.year?.let {
            Text(
                it.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun ShelfNameDialog(
    title: String,
    initialName: String = "",
    label: String = "Shelf name",
    placeholder: String = "e.g. Living Room Shelf A",
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(label) },
                placeholder = { Text(placeholder) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim()) },
                enabled = name.isNotBlank(),
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssignGroupTitlesSheet(
    sheetTitle: String,
    allTitles: List<TitleWithItems>,
    status: ItemStatus,
    isSelectedInitially: (TitleWithItems) -> Boolean,
    secondaryHint: (TitleWithItems) -> String?,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialSelected = remember(sheetTitle, allTitles, status) {
        allTitles.filter(isSelectedInitially).map { it.title.key }.toSet()
    }
    var selected by remember(initialSelected) { mutableStateOf(initialSelected) }
    var search by remember { mutableStateOf("") }

    val filtered = remember(allTitles, search) {
        if (search.isBlank()) allTitles
        else allTitles.filter {
            it.title.title.contains(search.trim(), ignoreCase = true) ||
                it.title.directors?.contains(search.trim(), ignoreCase = true) == true
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(sheetTitle, style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${selected.size} selected",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(onClick = {
                    onSave(selected)
                    onDismiss()
                }) {
                    Text("Save")
                }
            }

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search your titles…") },
                singleLine = true,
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
                    .heightIn(max = 380.dp),
            ) {
                items(filtered, key = { it.title.key }) { twi ->
                    val checked = twi.title.key in selected
                    val hint = secondaryHint(twi)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (checked) selected - twi.title.key else selected + twi.title.key
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                selected = if (isChecked) selected + twi.title.key else selected - twi.title.key
                            },
                        )
                        PosterImage(
                            path = twi.title.posterPath,
                            contentDescription = twi.title.title,
                            mediaType = twi.title.mediaType,
                            size = "w185",
                            modifier = Modifier.width(38.dp),
                            corner = 4.dp,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                twi.title.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOfNotNull(
                                twi.title.year?.toString(),
                                if (twi.title.mediaType == MediaType.TV) "TV" else "Movie",
                                hint?.takeIf { it.isNotEmpty() },
                            ).joinToString(" · ")
                            Text(
                                sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }
    }
}
