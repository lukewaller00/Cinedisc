package com.collector.app.ui.edit

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavHostController
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.DiscCondition
import com.collector.app.data.local.DiscFormat
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.MediaType
import com.collector.app.data.local.SeasonEntity
import com.collector.app.data.local.TitleEntity
import com.collector.app.data.repository.CollectionRepository
import com.collector.app.data.repository.TitleRepository
import com.collector.app.data.settings.SettingsRepository
import com.collector.app.domain.TitleCleaner
import com.collector.app.ui.components.Fmt
import com.collector.app.ui.components.PosterImage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class EditItemFormState(
    val initialized: Boolean = false,
    val isExisting: Boolean = false,
    val titleKey: String = "",
    val status: ItemStatus = ItemStatus.OWNED,
    val format: DiscFormat = DiscFormat.BLU_RAY,
    val edition: String = "",
    val selectedSeasons: Set<Int> = emptySet(),
    val completeSeries: Boolean = false,
    val region: String = "",
    val barcode: String = "",
    val discCount: String = "",
    val purchaseDate: Long? = null,
    val price: String = "",
    val condition: DiscCondition? = null,
    val location: String = "",
    val selectedTags: Set<String> = emptySet(),
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val saving: Boolean = false,
)

data class EditItemUiState(
    val form: EditItemFormState = EditItemFormState(),
    val title: TitleEntity? = null,
    val seasons: List<SeasonEntity> = emptyList(),
    val shelfNames: List<String> = emptyList(),
    val tagNames: List<String> = emptyList(),
    val currency: String = "£",
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class EditItemViewModel @Inject constructor(
    private val collection: CollectionRepository,
    private val titles: TitleRepository,
    settings: SettingsRepository,
    handle: SavedStateHandle,
) : ViewModel() {

    private val itemId: String? = handle.get<String>("itemId")?.takeIf { it.isNotBlank() }?.let(Uri::decode)
    private val titleKeyArg: String? = handle.get<String>("titleKey")?.takeIf { it.isNotBlank() }?.let(Uri::decode)
    private val statusArg: ItemStatus = handle.get<String>("status")
        ?.let { runCatching { ItemStatus.valueOf(it) }.getOrNull() }
        ?: ItemStatus.OWNED
    private val barcodeArg: String = handle.get<String>("barcode")?.let(Uri::decode).orEmpty()
    private val formatArg: DiscFormat = handle.get<String>("format")?.let(Uri::decode)
        ?.let { arg -> DiscFormat.entries.firstOrNull { it.name.equals(arg, true) || it.label.equals(arg, true) } }
        ?: DiscFormat.BLU_RAY
    private val editionArg: String = handle.get<String>("edition")?.let(Uri::decode).orEmpty()
    private val seasonsArg: Set<Int> = handle.get<String>("seasons")?.let(Uri::decode)
        ?.let { TitleCleaner.expandNumberList(it).toSet() }
        ?: emptySet()
    private val completeArg: Boolean = handle.get<Boolean>("complete") ?: false
    private val regionArg: String = handle.get<String>("region")?.let(Uri::decode).orEmpty()

    private val activeKey = MutableStateFlow<String?>(null)
    private val form = MutableStateFlow(EditItemFormState())

    val state: StateFlow<EditItemUiState> = combine(
        form,
        activeKey.filterNotNull().flatMapLatest { k ->
            combine(titles.observe(k), titles.observeSeasons(k)) { t, s -> t to s }
        },
        collection.observeAllShelfNames(),
        collection.observeAllTagNames(),
        settings.settings,
    ) { f, (t, s), shelves, tags, prefs ->
        EditItemUiState(form = f, title = t, seasons = s, shelfNames = shelves, tagNames = tags, currency = prefs.currency)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EditItemUiState())

    init {
        viewModelScope.launch {
            val existing = itemId?.let { collection.get(it) }
            if (existing != null) {
                activeKey.value = existing.titleKey
                form.value = EditItemFormState(
                    initialized = true,
                    isExisting = true,
                    titleKey = existing.titleKey,
                    status = existing.status,
                    format = existing.format,
                    edition = existing.edition.orEmpty(),
                    selectedSeasons = existing.seasonNumbers.toSet(),
                    completeSeries = existing.completeSeries,
                    region = existing.region.orEmpty(),
                    barcode = existing.barcode.orEmpty(),
                    discCount = existing.discCount?.toString().orEmpty(),
                    purchaseDate = existing.purchaseDate,
                    price = existing.price?.toString().orEmpty(),
                    condition = existing.condition,
                    location = existing.location.orEmpty(),
                    selectedTags = existing.tagList.toSet(),
                    notes = existing.notes.orEmpty(),
                    createdAt = existing.createdAt,
                )
                runCatching { titles.ensure(existing.titleKey, force = false) }
            } else {
                val key = titleKeyArg.orEmpty()
                activeKey.value = key.takeIf { it.isNotBlank() }
                form.value = EditItemFormState(
                    initialized = true,
                    isExisting = false,
                    titleKey = key,
                    status = statusArg,
                    format = formatArg,
                    edition = editionArg,
                    selectedSeasons = seasonsArg,
                    completeSeries = completeArg,
                    region = regionArg,
                    barcode = barcodeArg,
                    purchaseDate = if (statusArg == ItemStatus.OWNED) System.currentTimeMillis() else null,
                )
                if (key.isNotBlank()) runCatching { titles.ensure(key, force = false) }
            }
        }
    }

    fun update(block: EditItemFormState.() -> EditItemFormState) = form.update(block)

    fun toggleSeason(num: Int) = form.update { f ->
        val next = if (num in f.selectedSeasons) f.selectedSeasons - num else f.selectedSeasons + num
        f.copy(selectedSeasons = next, completeSeries = false)
    }

    fun toggleTag(tag: String) = form.update { f ->
        val next = if (tag in f.selectedTags) f.selectedTags - tag else f.selectedTags + tag
        f.copy(selectedTags = next)
    }

    fun addAndSelectTag(raw: String) {
        val clean = CollectionRepository.sanitizeTag(raw)
        if (clean.isBlank()) return
        form.update { f -> f.copy(selectedTags = f.selectedTags + clean) }
    }

    fun save(onDone: (String) -> Unit) {
        val f = form.value
        if (f.titleKey.isBlank() || f.saving) return
        viewModelScope.launch {
            form.update { it.copy(saving = true) }
            val entity = CollectionItemEntity(
                id = itemId ?: CollectionRepository.newId(),
                titleKey = f.titleKey,
                status = f.status,
                format = f.format,
                edition = f.edition.trim().ifBlank { null },
                seasons = if (f.completeSeries) "" else f.selectedSeasons.sorted().joinToString(","),
                completeSeries = f.completeSeries,
                region = f.region.trim().ifBlank { null },
                barcode = f.barcode.trim().ifBlank { null },
                discCount = f.discCount.trim().toIntOrNull(),
                purchaseDate = f.purchaseDate,
                price = f.price.trim().replace(',', '.').toDoubleOrNull(),
                condition = f.condition,
                location = f.location.trim().ifBlank { null },
                tags = f.selectedTags.sorted().joinToString("|"),
                notes = f.notes.trim().ifBlank { null },
                createdAt = f.createdAt,
            )
            collection.save(entity)
            form.update { it.copy(saving = false) }
            onDone(f.titleKey)
        }
    }

    fun delete(onDone: () -> Unit) {
        val id = itemId ?: return
        viewModelScope.launch {
            collection.delete(id)
            onDone()
        }
    }
}

private val editionSuggestions = listOf(
    "SteelBook",
    "Collector's Edition",
    "Criterion Collection",
    "Director's Cut",
    "Extended Edition",
    "Limited Edition",
)

private val regionSuggestions = listOf("Free", "A", "B", "C", "1", "2", "4")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditItemScreen(
    nav: NavHostController,
    vm: EditItemViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val f = state.form
    val title = state.title

    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showNewShelfDialog by remember { mutableStateOf(false) }
    var showNewTagDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (f.isExisting) "Edit copy" else "Add copy") },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (f.isExisting) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete copy")
                        }
                    }
                    TextButton(
                        onClick = { vm.save { nav.popBackStack() } },
                        enabled = f.initialized && f.titleKey.isNotBlank() && !f.saving,
                    ) {
                        Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Save")
                    }
                },
            )
        },
    ) { padding ->
        if (!f.initialized) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Title header summary
            if (title != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PosterImage(
                            path = title.posterPath,
                            contentDescription = title.title,
                            mediaType = title.mediaType,
                            modifier = Modifier.width(54.dp),
                            corner = 6.dp,
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(title.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            val sub = listOfNotNull(
                                title.year?.toString(),
                                if (title.mediaType == MediaType.TV) "TV Series" else "Movie",
                            ).joinToString(" · ")
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Status
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Collection status", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(ItemStatus.OWNED to "In Library", ItemStatus.WISHLIST to "Wishlist").forEachIndexed { idx, (st, label) ->
                        SegmentedButton(
                            selected = f.status == st,
                            onClick = { vm.update { copy(status = st) } },
                            shape = SegmentedButtonDefaults.itemShape(idx, 2),
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            // Format
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Disc format", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DiscFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = f.format == fmt,
                            onClick = { vm.update { copy(format = fmt) } },
                            label = { Text(fmt.label) },
                        )
                    }
                }
            }

            // TV Seasons section
            if (title?.mediaType == MediaType.TV) {
                val seasonChoices = remember(state.seasons, title.seasonCount) {
                    val fromTable = state.seasons.filter { it.seasonNumber > 0 }.map { it.seasonNumber to it.name }
                    if (fromTable.isNotEmpty()) fromTable
                    else (1..(title.seasonCount ?: 1)).map { it to "Season $it" }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Seasons included", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Mark as a complete series box set or pick individual seasons.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Complete", style = MaterialTheme.typography.labelMedium)
                                Switch(
                                    checked = f.completeSeries,
                                    onCheckedChange = { checked ->
                                        vm.update { copy(completeSeries = checked) }
                                    },
                                )
                            }
                        }
                        if (!f.completeSeries && seasonChoices.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                seasonChoices.forEach { (num, name) ->
                                    FilterChip(
                                        selected = num in f.selectedSeasons,
                                        onClick = { vm.toggleSeason(num) },
                                        label = { Text(if (name.startsWith("Season", true)) name else "S$num: $name") },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Edition
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = f.edition,
                    onValueChange = { v -> vm.update { copy(edition = v) } },
                    label = { Text("Edition (optional)") },
                    placeholder = { Text("e.g. SteelBook, Criterion Collection") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    editionSuggestions.forEach { suggestion ->
                        SuggestionChip(
                            onClick = { vm.update { copy(edition = suggestion) } },
                            label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                }
            }

            // Region + Disc count + Barcode
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = f.region,
                    onValueChange = { v -> vm.update { copy(region = v) } },
                    label = { Text("Region") },
                    placeholder = { Text("Free / B / 2") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = f.discCount,
                    onValueChange = { v -> vm.update { copy(discCount = v.filter(Char::isDigit)) } },
                    label = { Text("Discs") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(0.7f),
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                regionSuggestions.forEach { r ->
                    FilterChip(
                        selected = f.region.equals(r, ignoreCase = true),
                        onClick = { vm.update { copy(region = if (region.equals(r, true)) "" else r) } },
                        label = { Text("Region $r", style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            OutlinedTextField(
                value = f.barcode,
                onValueChange = { v -> vm.update { copy(barcode = v) } },
                label = { Text("Barcode (UPC / EAN)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            // Condition
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Condition", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DiscCondition.entries.forEach { cond ->
                        FilterChip(
                            selected = f.condition == cond,
                            onClick = { vm.update { copy(condition = if (condition == cond) null else cond) } },
                            label = { Text(cond.label) },
                        )
                    }
                }
            }

            // Price & Purchase Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = f.price,
                    onValueChange = { v -> vm.update { copy(price = v) } },
                    label = { Text("Price (${state.currency})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f),
                )
                OutlinedButton(
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1.2f).height(56.dp),
                ) {
                    Icon(Icons.Default.CalendarToday, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (f.purchaseDate != null) Fmt.date(f.purchaseDate) else "Purchase date")
                }
                if (f.purchaseDate != null) {
                    IconButton(onClick = { vm.update { copy(purchaseDate = null) } }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear date")
                    }
                }
            }

            if (f.status == ItemStatus.OWNED) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = f.location,
                        onValueChange = { v -> vm.update { copy(location = v) } },
                        label = { Text("Shelf / storage location") },
                        placeholder = { Text("e.g. Living room shelf A2") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        state.shelfNames.forEach { shelf ->
                            FilterChip(
                                selected = f.location.trim() == shelf,
                                onClick = {
                                    vm.update { copy(location = if (location.trim() == shelf) "" else shelf) }
                                },
                                label = { Text(shelf, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                        AssistChip(
                            onClick = { showNewShelfDialog = true },
                            label = { Text("New shelf", style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(16.dp)) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Custom tags", style = MaterialTheme.typography.titleSmall)
                val availableTags = remember(state.tagNames, f.selectedTags) {
                    (state.tagNames + f.selectedTags).distinct().sortedBy { it.lowercase() }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    availableTags.forEach { tag ->
                        FilterChip(
                            selected = tag in f.selectedTags,
                            onClick = { vm.toggleTag(tag) },
                            label = { Text("#$tag", style = MaterialTheme.typography.labelSmall) },
                        )
                    }
                    AssistChip(
                        onClick = { showNewTagDialog = true },
                        label = { Text("New tag", style = MaterialTheme.typography.labelSmall) },
                        leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(16.dp)) },
                    )
                }
            }

            OutlinedTextField(
                value = f.notes,
                onValueChange = { v -> vm.update { copy(notes = v) } },
                label = { Text("Notes") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                onClick = { vm.save { nav.popBackStack() } },
                enabled = !f.saving && f.titleKey.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (f.isExisting) "Save changes" else "Add to ${if (f.status == ItemStatus.OWNED) "Library" else "Wishlist"}")
            }

            if (f.isExisting) {
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Delete copy")
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (showDatePicker) {
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = f.purchaseDate ?: System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    vm.update { copy(purchaseDate = pickerState.selectedDateMillis) }
                    showDatePicker = false
                }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete copy?") },
            text = { Text("Remove this copy from your collection?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    vm.delete { nav.popBackStack() }
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showNewShelfDialog) {
        var shelfInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewShelfDialog = false },
            title = { Text("New shelf") },
            text = {
                OutlinedTextField(
                    value = shelfInput,
                    onValueChange = { shelfInput = it },
                    label = { Text("Shelf name") },
                    placeholder = { Text("e.g. Living Room Top") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = shelfInput.trim()
                        if (clean.isNotEmpty()) vm.update { copy(location = clean) }
                        showNewShelfDialog = false
                    },
                    enabled = shelfInput.isNotBlank(),
                ) { Text("Use shelf") }
            },
            dismissButton = {
                TextButton(onClick = { showNewShelfDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showNewTagDialog) {
        var tagInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewTagDialog = false },
            title = { Text("New custom tag") },
            text = {
                OutlinedTextField(
                    value = tagInput,
                    onValueChange = { tagInput = it },
                    label = { Text("Tag name") },
                    placeholder = { Text("e.g. Comfort Watch, Date Night, 4K Demo") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.addAndSelectTag(tagInput)
                        showNewTagDialog = false
                    },
                    enabled = CollectionRepository.sanitizeTag(tagInput).isNotBlank(),
                ) { Text("Add tag") }
            },
            dismissButton = {
                TextButton(onClick = { showNewTagDialog = false }) { Text("Cancel") }
            },
        )
    }
}
