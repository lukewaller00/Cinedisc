package com.collector.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.DiscFormat
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.MediaType
import com.collector.app.data.local.ShelfEntity
import com.collector.app.data.local.TagEntity
import com.collector.app.data.local.TitleEntity
import com.collector.app.data.local.TitleWithItems
import com.collector.app.data.repository.CollectionRepository
import com.collector.app.data.settings.LibraryViewMode
import com.collector.app.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SortOrder(val label: String) {
    TITLE("Title"),
    YEAR_DESC("Newest release"),
    YEAR_ASC("Oldest release"),
    ADDED("Recently added"),
    IMDB("IMDb rating"),
    TMDB("TMDB rating"),
    DIRECTOR("Director / Creator"),
    SHELF("Shelf"),
}

enum class ShelfGroupMode { SHELVES, TAGS }

data class LibraryFilters(
    val query: String = "",
    val mediaType: MediaType? = null,
    val format: DiscFormat? = null,
    val genres: Set<String> = emptySet(),
    val matchAllGenres: Boolean = false,
    val customTags: Set<String> = emptySet(),
    val matchAllCustomTags: Boolean = false,
    val director: String? = null,
    val minRating: Double? = null,
    val minRtScore: Int? = null,
    val certification: String? = null,
    val shelf: String? = null,
    val decade: Int? = null,
    val sort: SortOrder = SortOrder.TITLE,
) {
    val activeFilterCount: Int
        get() = listOfNotNull(
            mediaType,
            format,
            director,
            minRating,
            minRtScore,
            certification,
            shelf,
            decade,
        ).size + genres.size + customTags.size

    val hasActiveFilters: Boolean get() = activeFilterCount > 0

    companion object {
        const val UNSHELVED = "__unshelved__"
    }
}

data class ShelfSection(
    val name: String,
    val isUnshelved: Boolean,
    val isManaged: Boolean,
    val entries: List<TitleWithItems>,
)

data class LibraryUiState(
    val loading: Boolean = true,
    val entries: List<TitleWithItems> = emptyList(),
    val allTitles: List<TitleWithItems> = emptyList(),
    val shelfSections: List<ShelfSection> = emptyList(),
    val tagSections: List<ShelfSection> = emptyList(),
    val allShelfNames: List<String> = emptyList(),
    val allTagNames: List<String> = emptyList(),
    val totalTitles: Int = 0,
    val totalCopies: Int = 0,
    val genres: List<String> = emptyList(),
    val genreCounts: List<Pair<String, Int>> = emptyList(),
    val customTagCounts: List<Pair<String, Int>> = emptyList(),
    val directorCounts: List<Pair<String, Int>> = emptyList(),
    val certificationCounts: List<Pair<String, Int>> = emptyList(),
    val decadeCounts: List<Pair<Int, Int>> = emptyList(),
    val filters: LibraryFilters = LibraryFilters(),
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val groupMode: ShelfGroupMode = ShelfGroupMode.SHELVES,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val repo: CollectionRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val status = MutableStateFlow<ItemStatus?>(null)
    private val filters = MutableStateFlow(LibraryFilters())
    private val groupMode = MutableStateFlow(ShelfGroupMode.SHELVES)

    fun init(s: ItemStatus) { if (status.value == null) status.value = s }

    val state: StateFlow<LibraryUiState> = combine(
        status.filterNotNull().flatMapLatest { s -> repo.observeByStatus(s).map { list -> s to list } },
        repo.observeShelves(),
        repo.observeCustomTags(),
        combine(filters, groupMode) { f, gm -> f to gm },
        settings.settings,
    ) { (s, all), managedShelves, savedTags, (f, gm), prefs ->
        val relevant = all.map { twi -> twi to itemsForStatus(twi, s) }
        val filtered = relevant.filter { (twi, items) -> matchesFilters(twi.title, items, f) }
        val sorted = sortEntries(filtered, f.sort)

        val genreCounts = countValues(all) { it.title.genreList }
        val directorCounts = countValues(all) { directorList(it.title) }
        val certificationCounts = countValues(all) { listOfNotNull(it.title.certification?.trim()?.takeIf(String::isNotBlank)) }
        val decadeCounts = all.mapNotNull { it.title.year }
            .groupingBy { (it / 10) * 10 }
            .eachCount()
            .entries
            .sortedByDescending { it.key }
            .map { it.key to it.value }

        val customTagCounts = computeCustomTagCounts(relevant, savedTags)
        val allTagNames = customTagCounts.map { it.first }.sortedBy { it.lowercase() }

        val managedNames = managedShelves.map { it.name }
        val allItemLocations = relevant.flatMap { (_, items) ->
            items.mapNotNull { it.location?.trim()?.takeIf(String::isNotEmpty) }
        }.distinct().sorted()
        val allShelfNames = (managedNames + allItemLocations).distinct()

        val shelfSections = buildShelfSections(
            sorted = sorted,
            managedShelves = managedShelves,
            unmanagedFromItems = allItemLocations.filter { it !in managedNames },
            filters = f,
        )

        val tagSections = buildTagSections(
            sorted = sorted,
            savedTags = savedTags,
            unmanagedFromItems = relevant.flatMap { (_, items) -> items.flatMap { it.tagList } }.distinct(),
            filters = f,
        )

        LibraryUiState(
            loading = false,
            entries = sorted.map { it.first },
            allTitles = all.sortedBy { sortableTitle(it.title.title) },
            shelfSections = shelfSections,
            tagSections = tagSections,
            allShelfNames = allShelfNames,
            allTagNames = allTagNames,
            totalTitles = relevant.size,
            totalCopies = relevant.sumOf { it.second.size },
            genres = genreCounts.map { it.first }.sorted(),
            genreCounts = genreCounts,
            customTagCounts = customTagCounts,
            directorCounts = directorCounts,
            certificationCounts = certificationCounts,
            decadeCounts = decadeCounts,
            filters = f,
            viewMode = prefs.libraryViewMode,
            groupMode = gm,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    fun setQuery(q: String) = filters.update { it.copy(query = q) }
    fun setMediaType(t: MediaType?) = filters.update { it.copy(mediaType = t) }
    fun setFormat(f: DiscFormat?) = filters.update { it.copy(format = f) }
    fun toggleGenre(g: String) = filters.update { f ->
        f.copy(genres = if (g in f.genres) f.genres - g else f.genres + g)
    }
    fun clearGenres() = filters.update { it.copy(genres = emptySet()) }
    fun setMatchAllGenres(all: Boolean) = filters.update { it.copy(matchAllGenres = all) }

    fun toggleCustomTag(tag: String) = filters.update { f ->
        f.copy(customTags = if (tag in f.customTags) f.customTags - tag else f.customTags + tag)
    }
    fun setSingleCustomTag(tag: String?) = filters.update { f ->
        f.copy(customTags = if (tag == null) emptySet() else setOf(tag))
    }
    fun clearCustomTags() = filters.update { it.copy(customTags = emptySet()) }
    fun setMatchAllCustomTags(all: Boolean) = filters.update { it.copy(matchAllCustomTags = all) }

    fun setDirector(d: String?) = filters.update { it.copy(director = d) }
    fun setMinRating(r: Double?) = filters.update { it.copy(minRating = r) }
    fun setMinRtScore(r: Int?) = filters.update { it.copy(minRtScore = r) }
    fun setCertification(c: String?) = filters.update { it.copy(certification = c) }
    fun setShelf(s: String?) = filters.update { it.copy(shelf = s) }
    fun setDecade(d: Int?) = filters.update { it.copy(decade = d) }
    fun setSort(s: SortOrder) = filters.update { it.copy(sort = s) }
    fun clearFilters() = filters.update { LibraryFilters(query = it.query, sort = it.sort) }
    fun setViewMode(mode: LibraryViewMode) = viewModelScope.launch { settings.setLibraryViewMode(mode) }
    fun setGroupMode(mode: ShelfGroupMode) { groupMode.value = mode }
    fun markOwned(itemId: String) = viewModelScope.launch { repo.markOwned(itemId) }

    fun createShelf(name: String) = viewModelScope.launch { repo.createShelf(name) }
    fun renameShelf(oldName: String, newName: String) = viewModelScope.launch {
        repo.renameShelf(oldName, newName)
        filters.update { if (it.shelf == oldName) it.copy(shelf = newName.trim()) else it }
    }
    fun deleteShelf(name: String) = viewModelScope.launch {
        repo.deleteShelf(name)
        filters.update { if (it.shelf == name) it.copy(shelf = null) else it }
    }
    fun moveShelf(name: String, delta: Int) = viewModelScope.launch { repo.moveShelf(name, delta) }
    fun assignTitlesToShelf(shelfName: String?, titleKeys: Set<String>) = viewModelScope.launch {
        val currentStatus = status.value ?: return@launch
        repo.assignTitlesToShelf(shelfName, titleKeys, currentStatus)
    }

    fun createTag(name: String) = viewModelScope.launch { repo.createTag(name) }
    fun renameTag(oldName: String, newName: String) = viewModelScope.launch {
        repo.renameTag(oldName, newName)
        val clean = CollectionRepository.sanitizeTag(newName)
        if (clean.isNotBlank()) {
            filters.update { f ->
                if (oldName in f.customTags) f.copy(customTags = (f.customTags - oldName) + clean) else f
            }
        }
    }
    fun deleteTag(name: String) = viewModelScope.launch {
        repo.deleteTag(name)
        filters.update { f -> if (name in f.customTags) f.copy(customTags = f.customTags - name) else f }
    }
    fun assignTitlesToTag(tagName: String, titleKeys: Set<String>) = viewModelScope.launch {
        val currentStatus = status.value ?: return@launch
        repo.assignTitlesToTag(tagName, titleKeys, currentStatus)
    }

    private fun itemsForStatus(twi: TitleWithItems, s: ItemStatus): List<CollectionItemEntity> =
        if (s == ItemStatus.OWNED) twi.owned else twi.wishlist

    private fun matchesFilters(
        t: TitleEntity,
        items: List<CollectionItemEntity>,
        f: LibraryFilters,
    ): Boolean {
        if (f.query.isNotBlank()) {
            val q = f.query
            val hit = t.title.contains(q, true) ||
                t.originalTitle?.contains(q, true) == true ||
                t.directors?.contains(q, true) == true ||
                t.genreList.any { it.contains(q, true) } ||
                items.any {
                    it.edition?.contains(q, true) == true ||
                        it.location?.contains(q, true) == true ||
                        it.tagList.any { tag -> tag.contains(q, true) } ||
                        it.notes?.contains(q, true) == true
                }
            if (!hit) return false
        }
        if (f.mediaType != null && t.mediaType != f.mediaType) return false
        if (f.format != null && items.none { it.format == f.format }) return false
        if (f.genres.isNotEmpty()) {
            val titleGenres = t.genreList
            val ok = if (f.matchAllGenres) f.genres.all { it in titleGenres } else f.genres.any { it in titleGenres }
            if (!ok) return false
        }
        if (f.customTags.isNotEmpty()) {
            val copyTags = items.flatMap { it.tagList }.toSet()
            val ok = if (f.matchAllCustomTags) f.customTags.all { it in copyTags } else f.customTags.any { it in copyTags }
            if (!ok) return false
        }
        if (f.director != null && directorList(t).none { it.equals(f.director, ignoreCase = true) }) return false
        if (f.minRating != null) {
            val score = t.imdbRating ?: t.tmdbRating
            if (score == null || score < f.minRating) return false
        }
        if (f.minRtScore != null) {
            if (t.rtScore == null || t.rtScore < f.minRtScore) return false
        }
        if (f.certification != null && !t.certification.equals(f.certification, ignoreCase = true)) return false
        if (f.decade != null) {
            val y = t.year ?: return false
            if ((y / 10) * 10 != f.decade) return false
        }
        if (f.shelf != null) {
            val ok = if (f.shelf == LibraryFilters.UNSHELVED) {
                items.all { it.location.isNullOrBlank() }
            } else {
                items.any { it.location?.trim() == f.shelf }
            }
            if (!ok) return false
        }
        return true
    }

    private fun sortEntries(
        list: List<Pair<TitleWithItems, List<CollectionItemEntity>>>,
        sort: SortOrder,
    ): List<Pair<TitleWithItems, List<CollectionItemEntity>>> = when (sort) {
        SortOrder.TITLE -> list.sortedBy { sortableTitle(it.first.title.title) }
        SortOrder.YEAR_DESC -> list.sortedByDescending { it.first.title.year ?: 0 }
        SortOrder.YEAR_ASC -> list.sortedBy { it.first.title.year ?: 9999 }
        SortOrder.ADDED -> list.sortedByDescending { p -> p.second.maxOfOrNull { it.createdAt } ?: 0 }
        SortOrder.IMDB -> list.sortedByDescending { it.first.title.imdbRating ?: -1.0 }
        SortOrder.TMDB -> list.sortedByDescending { it.first.title.tmdbRating ?: -1.0 }
        SortOrder.DIRECTOR -> list.sortedWith(
            compareBy<Pair<TitleWithItems, List<CollectionItemEntity>>> {
                directorList(it.first.title).firstOrNull()?.lowercase() ?: "zzz"
            }.thenBy { sortableTitle(it.first.title.title) },
        )
        SortOrder.SHELF -> list.sortedWith(
            compareBy<Pair<TitleWithItems, List<CollectionItemEntity>>> { (_, items) ->
                items.firstNotNullOfOrNull { it.location?.trim()?.takeIf(String::isNotEmpty) }?.lowercase() ?: "zzz"
            }.thenBy { sortableTitle(it.first.title.title) },
        )
    }

    private fun buildShelfSections(
        sorted: List<Pair<TitleWithItems, List<CollectionItemEntity>>>,
        managedShelves: List<ShelfEntity>,
        unmanagedFromItems: List<String>,
        filters: LibraryFilters,
    ): List<ShelfSection> {
        val managedSet = managedShelves.map { it.name }.toSet()
        val orderedNames = (managedShelves.map { it.name } + unmanagedFromItems).distinct()
        val showEmptyManaged = !filters.hasActiveFilters && filters.query.isBlank()

        val sections = mutableListOf<ShelfSection>()
        for (shelfName in orderedNames) {
            if (filters.shelf != null && filters.shelf != shelfName) continue
            val entries = sorted.filter { (_, items) ->
                items.any { it.location?.trim() == shelfName }
            }.map { it.first }
            val isManaged = shelfName in managedSet
            if (entries.isNotEmpty() || (isManaged && showEmptyManaged)) {
                sections += ShelfSection(
                    name = shelfName,
                    isUnshelved = false,
                    isManaged = isManaged,
                    entries = entries,
                )
            }
        }

        if (filters.shelf == null || filters.shelf == LibraryFilters.UNSHELVED) {
            val unshelved = sorted.filter { (_, items) ->
                items.all { it.location.isNullOrBlank() }
            }.map { it.first }
            if (unshelved.isNotEmpty()) {
                sections += ShelfSection(
                    name = "Unshelved",
                    isUnshelved = true,
                    isManaged = false,
                    entries = unshelved,
                )
            }
        }
        return sections
    }

    private fun buildTagSections(
        sorted: List<Pair<TitleWithItems, List<CollectionItemEntity>>>,
        savedTags: List<TagEntity>,
        unmanagedFromItems: List<String>,
        filters: LibraryFilters,
    ): List<ShelfSection> {
        val managedSet = savedTags.map { it.name }.toSet()
        val orderedNames = (savedTags.map { it.name } + unmanagedFromItems)
            .distinct()
            .sortedBy { it.lowercase() }
        val showEmptyManaged = !filters.hasActiveFilters && filters.query.isBlank()

        val sections = mutableListOf<ShelfSection>()
        for (tagName in orderedNames) {
            if (filters.customTags.isNotEmpty() && !filters.matchAllCustomTags && tagName !in filters.customTags) continue
            val entries = sorted.filter { (_, items) ->
                items.any { tagName in it.tagList }
            }.map { it.first }
            val isManaged = tagName in managedSet
            if (entries.isNotEmpty() || (isManaged && showEmptyManaged)) {
                sections += ShelfSection(
                    name = tagName,
                    isUnshelved = false,
                    isManaged = isManaged,
                    entries = entries,
                )
            }
        }

        if (filters.customTags.isEmpty()) {
            val untagged = sorted.filter { (_, items) ->
                items.all { it.tagList.isEmpty() }
            }.map { it.first }
            if (untagged.isNotEmpty()) {
                sections += ShelfSection(
                    name = "Untagged",
                    isUnshelved = true,
                    isManaged = false,
                    entries = untagged,
                )
            }
        }
        return sections
    }

    private fun computeCustomTagCounts(
        relevant: List<Pair<TitleWithItems, List<CollectionItemEntity>>>,
        savedTags: List<TagEntity>,
    ): List<Pair<String, Int>> {
        val counts = mutableMapOf<String, Int>()
        savedTags.forEach { counts[it.name] = 0 }
        for ((_, items) in relevant) {
            items.flatMap { it.tagList }.distinct().forEach { tag ->
                counts[tag] = (counts[tag] ?: 0) + 1
            }
        }
        return counts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
            .map { it.key to it.value }
    }

    private fun countValues(
        list: List<TitleWithItems>,
        extract: (TitleWithItems) -> List<String>,
    ): List<Pair<String, Int>> = list
        .flatMap { extract(it).distinct() }
        .groupingBy { it }
        .eachCount()
        .entries
        .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
        .map { it.key to it.value }

    companion object {
        /** "The Matrix" sorts under M. */
        fun sortableTitle(t: String): String = t.lowercase().removePrefix("the ").removePrefix("a ").removePrefix("an ")

        fun directorList(t: TitleEntity): List<String> =
            t.directors.orEmpty().split(',').map { it.trim() }.filter { it.isNotBlank() }
    }
}
