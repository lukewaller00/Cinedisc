package com.collector.app.data.repository

import androidx.room.withTransaction
import com.collector.app.data.local.CollectionDao
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.CollectorDatabase
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.ShelfDao
import com.collector.app.data.local.ShelfEntity
import com.collector.app.data.local.TagDao
import com.collector.app.data.local.TagEntity
import com.collector.app.data.local.TitleDao
import com.collector.app.data.local.TitleWithItems
import com.collector.app.data.sync.SyncScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CollectionRepository @Inject constructor(
    private val db: CollectorDatabase,
    private val dao: CollectionDao,
    private val titleDao: TitleDao,
    private val shelfDao: ShelfDao,
    private val tagDao: TagDao,
    private val syncScheduler: SyncScheduler,
) {
    fun observeByStatus(status: ItemStatus): Flow<List<TitleWithItems>> = titleDao.observeByStatus(status)
    fun observeTitleWithItems(key: String): Flow<TitleWithItems?> = titleDao.observeWithItems(key)
    fun observeItem(id: String): Flow<CollectionItemEntity?> = dao.observe(id)
    fun observeAllItems(): Flow<List<CollectionItemEntity>> = dao.observeAll()
    fun observeShelves(): Flow<List<ShelfEntity>> = shelfDao.observeAll()
    fun observeCustomTags(): Flow<List<TagEntity>> = tagDao.observeAll()

    fun observeAllShelfNames(): Flow<List<String>> = combine(
        shelfDao.observeAll(),
        dao.observeDistinctLocations(),
    ) { shelves, locations ->
        (shelves.map { it.name } + locations.map { it.trim() }.filter { it.isNotEmpty() }).distinct()
    }

    fun observeAllTagNames(): Flow<List<String>> = combine(
        tagDao.observeAll(),
        dao.observeAll(),
    ) { savedTags, items ->
        (savedTags.map { it.name } + items.flatMap { it.tagList })
            .distinct()
            .sortedBy { it.lowercase() }
    }

    suspend fun get(id: String) = dao.get(id)
    suspend fun findByBarcode(barcode: String) = dao.findByBarcode(barcode)
    suspend fun forTitle(key: String) = dao.forTitle(key)

    suspend fun save(item: CollectionItemEntity): CollectionItemEntity {
        val cleanLocation = item.location?.trim()?.ifBlank { null }
        val cleanTags = item.tagList.map { sanitizeTag(it) }.filter { it.isNotBlank() }.distinct()
        val toSave = item.copy(
            id = item.id.ifBlank { UUID.randomUUID().toString() },
            location = cleanLocation,
            tags = cleanTags.joinToString("|"),
            updatedAt = System.currentTimeMillis(),
        )
        db.withTransaction {
            dao.upsert(toSave)
            if (cleanLocation != null) ensureShelfExists(cleanLocation)
            if (cleanTags.isNotEmpty()) ensureTagsExist(cleanTags)
        }
        syncScheduler.onLocalChange()
        return toSave
    }

    suspend fun delete(id: String) {
        val item = dao.get(id) ?: return
        dao.upsert(item.copy(deleted = true, updatedAt = System.currentTimeMillis()))
        syncScheduler.onLocalChange()
    }

    suspend fun restore(id: String) {
        val item = dao.get(id) ?: return
        dao.upsert(item.copy(deleted = false, updatedAt = System.currentTimeMillis()))
        syncScheduler.onLocalChange()
    }

    /** "I bought it" – moves a wishlist entry into the library. */
    suspend fun markOwned(id: String) {
        val item = dao.get(id) ?: return
        dao.upsert(
            item.copy(
                status = ItemStatus.OWNED,
                purchaseDate = item.purchaseDate ?: System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
            ),
        )
        syncScheduler.onLocalChange()
    }

    // ---------- Shelves ----------

    suspend fun createShelf(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val existing = shelfDao.all()
        if (existing.any { it.name == trimmed }) return
        val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        shelfDao.upsert(ShelfEntity(name = trimmed, sortOrder = nextOrder))
        syncScheduler.onLocalChange()
    }

    suspend fun renameShelf(oldName: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank() || trimmed == oldName) return
        db.withTransaction {
            val existing = shelfDao.all()
            val oldEntity = existing.firstOrNull { it.name == oldName }
            val nextOrder = oldEntity?.sortOrder ?: ((existing.maxOfOrNull { it.sortOrder } ?: -1) + 1)
            val createdAt = oldEntity?.createdAt ?: System.currentTimeMillis()
            if (oldEntity != null) shelfDao.delete(oldName)
            if (existing.none { it.name == trimmed }) {
                shelfDao.upsert(ShelfEntity(name = trimmed, sortOrder = nextOrder, createdAt = createdAt))
            }
            dao.renameShelfLocation(oldName, trimmed, System.currentTimeMillis())
        }
        syncScheduler.onLocalChange()
    }

    suspend fun deleteShelf(name: String) {
        db.withTransaction {
            shelfDao.delete(name)
            dao.clearShelfLocation(name, System.currentTimeMillis())
        }
        syncScheduler.onLocalChange()
    }

    suspend fun moveShelf(name: String, delta: Int) {
        if (delta == 0) return
        val shelves = shelfDao.all()
        val idx = shelves.indexOfFirst { it.name == name }
        if (idx == -1) return
        val target = (idx + delta).coerceIn(0, shelves.lastIndex)
        if (target == idx) return
        val reordered = shelves.toMutableList().apply {
            val moved = removeAt(idx)
            add(target, moved)
        }.mapIndexed { i, shelf -> shelf.copy(sortOrder = i) }
        shelfDao.upsertAll(reordered)
        syncScheduler.onLocalChange()
    }

    /** Assigns all copies (of [status]) for [titleKeys] to [shelfName], and unassigns titles removed from [shelfName]. */
    suspend fun assignTitlesToShelf(shelfName: String?, titleKeys: Set<String>, status: ItemStatus) {
        val target = shelfName?.trim()?.ifBlank { null }
        val now = System.currentTimeMillis()
        val all = dao.byStatus(status)
        val changed = mutableListOf<CollectionItemEntity>()
        for (item in all) {
            val shouldBeHere = item.titleKey in titleKeys
            when {
                shouldBeHere && item.location != target -> {
                    changed += item.copy(location = target, updatedAt = now)
                }
                !shouldBeHere && target != null && item.location == target -> {
                    changed += item.copy(location = null, updatedAt = now)
                }
            }
        }
        db.withTransaction {
            if (target != null) ensureShelfExists(target)
            if (changed.isNotEmpty()) dao.upsertAll(changed)
        }
        if (changed.isNotEmpty() || target != null) syncScheduler.onLocalChange()
    }

    // ---------- Custom Tags ----------

    suspend fun createTag(name: String) {
        val clean = sanitizeTag(name)
        if (clean.isBlank()) return
        val existing = tagDao.all()
        if (existing.any { it.name == clean }) return
        tagDao.upsert(TagEntity(name = clean))
        syncScheduler.onLocalChange()
    }

    suspend fun renameTag(oldName: String, newName: String) {
        val clean = sanitizeTag(newName)
        if (clean.isBlank() || clean == oldName) return
        db.withTransaction {
            val existing = tagDao.all()
            val oldEntity = existing.firstOrNull { it.name == oldName }
            val createdAt = oldEntity?.createdAt ?: System.currentTimeMillis()
            if (oldEntity != null) tagDao.delete(oldName)
            if (existing.none { it.name == clean }) {
                tagDao.upsert(TagEntity(name = clean, createdAt = createdAt))
            }
            rewriteItemTags(dao.allIncludingDeleted().filter { !it.deleted }) { tags ->
                if (oldName in tags) tags.map { if (it == oldName) clean else it }.distinct() else tags
            }
        }
        syncScheduler.onLocalChange()
    }

    suspend fun deleteTag(name: String) {
        db.withTransaction {
            tagDao.delete(name)
            rewriteItemTags(dao.allIncludingDeleted().filter { !it.deleted }) { tags ->
                if (name in tags) tags.filter { it != name } else tags
            }
        }
        syncScheduler.onLocalChange()
    }

    suspend fun assignTitlesToTag(tagName: String, titleKeys: Set<String>, status: ItemStatus) {
        val clean = sanitizeTag(tagName)
        if (clean.isBlank()) return
        db.withTransaction {
            ensureTagsExist(listOf(clean))
            rewriteItemTags(dao.byStatus(status)) { tags ->
                // Managed via outer check below
                tags
            }
            val now = System.currentTimeMillis()
            val changed = dao.byStatus(status).mapNotNull { item ->
                val current = item.tagList
                val shouldHave = item.titleKey in titleKeys
                val updated = if (shouldHave) (current + clean).distinct() else current.filter { it != clean }
                if (updated == current) null else item.copy(tags = updated.joinToString("|"), updatedAt = now)
            }
            if (changed.isNotEmpty()) dao.upsertAll(changed)
        }
        syncScheduler.onLocalChange()
    }

    private suspend fun rewriteItemTags(
        items: List<CollectionItemEntity>,
        transform: (List<String>) -> List<String>,
    ) {
        val now = System.currentTimeMillis()
        val changed = items.mapNotNull { item ->
            val current = item.tagList
            val next = transform(current)
            if (next == current) null else item.copy(tags = next.joinToString("|"), updatedAt = now)
        }
        if (changed.isNotEmpty()) dao.upsertAll(changed)
    }

    private suspend fun ensureShelfExists(name: String) {
        val existing = shelfDao.all()
        if (existing.none { it.name == name }) {
            val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
            shelfDao.upsert(ShelfEntity(name = name, sortOrder = nextOrder))
        }
    }

    private suspend fun ensureTagsExist(names: List<String>) {
        val existing = tagDao.all().map { it.name }.toSet()
        val missing = names.filter { it !in existing }.map { TagEntity(name = it) }
        if (missing.isNotEmpty()) tagDao.upsertAll(missing)
    }

    companion object {
        fun newId(): String = UUID.randomUUID().toString()
        fun sanitizeTag(raw: String): String = raw.replace("|", "").trim()
    }
}
