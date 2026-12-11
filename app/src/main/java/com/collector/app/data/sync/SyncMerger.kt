package com.collector.app.data.sync

import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.PricePointEntity
import com.collector.app.data.local.ShelfEntity
import com.collector.app.data.local.TagEntity
import com.collector.app.data.local.TitleEntity
import kotlinx.serialization.Serializable

/** The document stored in the cloud / exported as a backup file. */
@Serializable
data class SyncPayload(
    val schemaVersion: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val items: List<CollectionItemEntity> = emptyList(),
    val titles: List<TitleEntity> = emptyList(),
    val shelves: List<ShelfEntity> = emptyList(),
    val customTags: List<TagEntity> = emptyList(),
    val priceHistory: List<PricePointEntity> = emptyList(),
)

object SyncMerger {

    data class Result(
        /** Full merged item set (including tombstones). */
        val merged: List<CollectionItemEntity>,
        /** Items whose local copy must be inserted/updated. */
        val localChanges: List<CollectionItemEntity>,
        /** True if the remote copy differs from the merged result and should be re-uploaded. */
        val remoteChanged: Boolean,
    )

    /**
     * Last-writer-wins per item, keyed by id and compared on [CollectionItemEntity.updatedAt].
     * Tombstones (deleted=true) participate like any other edit, so deletes propagate across devices.
     * Ties prefer the local copy.
     */
    fun merge(local: List<CollectionItemEntity>, remote: List<CollectionItemEntity>): Result {
        val localById = local.associateBy { it.id }
        val remoteById = remote.associateBy { it.id }
        val merged = mutableListOf<CollectionItemEntity>()
        val localChanges = mutableListOf<CollectionItemEntity>()
        var remoteChanged = false

        for (id in (localById.keys + remoteById.keys)) {
            val l = localById[id]
            val r = remoteById[id]
            val winner = when {
                l == null -> r!!.also { localChanges += it }
                r == null -> l.also { remoteChanged = true }
                r.updatedAt > l.updatedAt -> r.also { if (it != l) localChanges += it }
                else -> l.also { if (it != r) remoteChanged = true }
            }
            merged += winner
        }
        return Result(merged.sortedBy { it.createdAt }, localChanges, remoteChanged)
    }

    /** Drops tombstones older than [maxAgeMs] so the sync file doesn't grow forever. */
    fun pruneTombstones(items: List<CollectionItemEntity>, now: Long, maxAgeMs: Long = 90L * 24 * 60 * 60 * 1000) =
        items.filter { !it.deleted || now - it.updatedAt < maxAgeMs }

    /** Merge title metadata, keeping whichever copy was fetched most recently. */
    fun mergeTitles(local: List<TitleEntity>, remote: List<TitleEntity>): List<TitleEntity> {
        val byKey = local.associateBy { it.key }.toMutableMap()
        remote.forEach { r ->
            val l = byKey[r.key]
            if (l == null || r.detailsFetchedAt > l.detailsFetchedAt) byKey[r.key] = r
        }
        return byKey.values.toList()
    }

    /** Merge shelf definitions by name, preserving local order and pulling new shelves from remote. */
    fun mergeShelves(local: List<ShelfEntity>, remote: List<ShelfEntity>): List<ShelfEntity> {
        val byName = local.associateBy { it.name }.toMutableMap()
        remote.forEach { r ->
            if (r.name.isNotBlank() && r.name !in byName) byName[r.name] = r
        }
        return byName.values.sortedWith(compareBy<ShelfEntity> { it.sortOrder }.thenBy { it.createdAt })
    }

    /** Merge custom tag definitions by name. */
    fun mergeTags(local: List<TagEntity>, remote: List<TagEntity>): List<TagEntity> {
        val byName = local.associateBy { it.name }.toMutableMap()
        remote.forEach { r ->
            if (r.name.isNotBlank() && r.name !in byName) byName[r.name] = r
        }
        return byName.values.sortedBy { it.name.lowercase() }
    }

    /** Merge daily price snapshots by id, keeping the most recently recorded snapshot. */
    fun mergePriceHistory(local: List<PricePointEntity>, remote: List<PricePointEntity>): List<PricePointEntity> {
        val byId = local.associateBy { it.id }.toMutableMap()
        remote.forEach { r ->
            val l = byId[r.id]
            if (l == null || r.recordedAt > l.recordedAt) byId[r.id] = r
        }
        return byId.values.sortedWith(compareBy<PricePointEntity> { it.dayKey }.thenBy { it.itemId })
    }
}
