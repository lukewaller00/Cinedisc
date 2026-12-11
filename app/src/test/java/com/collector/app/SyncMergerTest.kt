package com.collector.app

import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.DiscFormat
import com.collector.app.data.local.ItemStatus
import com.collector.app.data.local.PricePointEntity
import com.collector.app.data.local.ShelfEntity
import com.collector.app.data.local.TagEntity
import com.collector.app.data.sync.SyncMerger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergerTest {

    private fun item(
        id: String,
        updatedAt: Long,
        edition: String? = null,
        deleted: Boolean = false,
        createdAt: Long = 100L,
    ) = CollectionItemEntity(
        id = id,
        titleKey = "movie:603",
        status = ItemStatus.OWNED,
        format = DiscFormat.BLU_RAY,
        edition = edition,
        createdAt = createdAt,
        updatedAt = updatedAt,
        deleted = deleted,
    )

    @Test
    fun mergesDisjointCollections() {
        val local = listOf(item("a", updatedAt = 10))
        val remote = listOf(item("b", updatedAt = 20))

        val res = SyncMerger.merge(local, remote)

        assertEquals(setOf("a", "b"), res.merged.map { it.id }.toSet())
        assertEquals(listOf("b"), res.localChanges.map { it.id })
        assertTrue(res.remoteChanged)
    }

    @Test
    fun newerRemoteWinsAndUpdatesLocal() {
        val local = listOf(item("a", updatedAt = 100, edition = "Standard"))
        val remote = listOf(item("a", updatedAt = 200, edition = "SteelBook"))

        val res = SyncMerger.merge(local, remote)

        assertEquals("SteelBook", res.merged.single().edition)
        assertEquals("SteelBook", res.localChanges.single().edition)
        assertFalse(res.remoteChanged)
    }

    @Test
    fun newerLocalWinsAndFlagsRemoteUpdate() {
        val local = listOf(item("a", updatedAt = 300, edition = "Criterion"))
        val remote = listOf(item("a", updatedAt = 200, edition = "Standard"))

        val res = SyncMerger.merge(local, remote)

        assertEquals("Criterion", res.merged.single().edition)
        assertTrue(res.localChanges.isEmpty())
        assertTrue(res.remoteChanged)
    }

    @Test
    fun newerTombstonePropagatesDeletion() {
        val local = listOf(item("a", updatedAt = 100, deleted = false))
        val remote = listOf(item("a", updatedAt = 500, deleted = true))

        val res = SyncMerger.merge(local, remote)

        assertTrue(res.merged.single().deleted)
        assertTrue(res.localChanges.single().deleted)
    }

    @Test
    fun prunesExpiredTombstonesOnly() {
        val now = 1_000_000L
        val maxAge = 10_000L
        val items = listOf(
            item("active-old", updatedAt = 1, deleted = false),
            item("tombstone-fresh", updatedAt = now - 5_000L, deleted = true),
            item("tombstone-expired", updatedAt = now - 15_000L, deleted = true),
        )

        val kept = SyncMerger.pruneTombstones(items, now = now, maxAgeMs = maxAge)

        assertEquals(setOf("active-old", "tombstone-fresh"), kept.map { it.id }.toSet())
    }

    @Test
    fun mergesShelvesByNamePreservingLocalOrderAndPullingRemote() {
        val local = listOf(
            ShelfEntity("Living Room", sortOrder = 0, createdAt = 10),
            ShelfEntity("4K Steelbooks", sortOrder = 1, createdAt = 20),
        )
        val remote = listOf(
            ShelfEntity("4K Steelbooks", sortOrder = 99, createdAt = 50),
            ShelfEntity("Office Box Sets", sortOrder = 2, createdAt = 30),
        )

        val merged = SyncMerger.mergeShelves(local, remote)

        assertEquals(listOf("Living Room", "4K Steelbooks", "Office Box Sets"), merged.map { it.name })
        assertEquals(1, merged.first { it.name == "4K Steelbooks" }.sortOrder)
    }

    @Test
    fun mergesTagsAndParsesItemTagList() {
        val local = listOf(TagEntity("Comfort Watch"), TagEntity("Date Night"))
        val remote = listOf(TagEntity("Date Night"), TagEntity("4K Demo"))

        val merged = SyncMerger.mergeTags(local, remote)
        assertEquals(listOf("4K Demo", "Comfort Watch", "Date Night"), merged.map { it.name })

        val taggedItem = item("t1", updatedAt = 1L).copy(tags = "Comfort Watch|4K Demo|")
        assertEquals(listOf("Comfort Watch", "4K Demo"), taggedItem.tagList)
    }

    @Test
    fun mergesPriceHistoryKeepingMostRecentSnapshotPerId() {
        val local = listOf(
            PricePointEntity("a:2026-11-01", "a", "2026-11-01", 100L, 5.0, 4.0, 6.0, 3, "GBP"),
            PricePointEntity("a:2026-11-02", "a", "2026-11-02", 500L, 6.5, 5.0, 8.0, 4, "GBP"),
        )
        val remote = listOf(
            PricePointEntity("a:2026-11-01", "a", "2026-11-01", 300L, 5.5, 4.0, 7.0, 5, "GBP"),
            PricePointEntity("b:2026-11-03", "b", "2026-11-03", 400L, 12.0, 10.0, 14.0, 2, "GBP"),
        )

        val merged = SyncMerger.mergePriceHistory(local, remote)

        assertEquals(3, merged.size)
        assertEquals(5.5, merged.first { it.id == "a:2026-11-01" }.medianPrice, 0.001)
        assertEquals(6.5, merged.first { it.id == "a:2026-11-02" }.medianPrice, 0.001)
        assertEquals(12.0, merged.first { it.id == "b:2026-11-03" }.medianPrice, 0.001)
    }
}
