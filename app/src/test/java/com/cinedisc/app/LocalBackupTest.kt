package com.cinedisc.app

import com.cinedisc.app.data.local.CollectionItemEntity
import com.cinedisc.app.data.local.DiscFormat
import com.cinedisc.app.data.local.ItemStatus
import com.cinedisc.app.data.local.MediaType
import com.cinedisc.app.data.local.PricePointEntity
import com.cinedisc.app.data.local.ShelfEntity
import com.cinedisc.app.data.local.TagEntity
import com.cinedisc.app.data.local.TitleEntity
import com.cinedisc.app.data.sync.LocalBackupFiles
import com.cinedisc.app.data.sync.SyncPayload
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalBackupTest {

    @Test
    fun datedFileName_formatsDateAndTimestampSafely() {
        val sampleMillis = 1_765_456_200_000L // 2025-12-11
        val dateOnly = LocalBackupFiles.datedFileName(nowMillis = sampleMillis, includeTime = false)
        val withTime = LocalBackupFiles.datedFileName(nowMillis = sampleMillis, includeTime = true)

        assertTrue(dateOnly.matches(Regex("""cinedisc-backup-\d{4}-\d{2}-\d{2}\.json""")))
        assertTrue(withTime.matches(Regex("""cinedisc-backup-\d{4}-\d{2}-\d{2}-\d{4}\.json""")))
    }

    @Test
    fun syncPayload_roundTripPreservesDataWithoutApiKeys() {
        val payload = SyncPayload(
            exportedAt = 1_765_456_200_000L,
            items = listOf(
                CollectionItemEntity(
                    id = "item-1",
                    titleKey = "movie:106646",
                    status = ItemStatus.OWNED,
                    format = DiscFormat.BLU_RAY,
                    barcode = "5050582972832",
                    location = "Living Room Shelf",
                    tags = "4K Upgrade|Crime",
                    createdAt = 100L,
                    updatedAt = 200L,
                ),
            ),
            titles = listOf(
                TitleEntity(
                    key = "movie:106646",
                    mediaType = MediaType.MOVIE,
                    tmdbId = 106646,
                    title = "The Wolf of Wall Street",
                    year = 2013,
                ),
            ),
            shelves = listOf(ShelfEntity(name = "Living Room Shelf", sortOrder = 0, createdAt = 50L)),
            customTags = listOf(TagEntity(name = "Crime", createdAt = 50L)),
            priceHistory = listOf(
                PricePointEntity(
                    id = "item-1:2026-12-11",
                    itemId = "item-1",
                    dayKey = "2026-12-11",
                    recordedAt = 250L,
                    medianPrice = 4.99,
                    lowPrice = 3.50,
                    highPrice = 6.99,
                    sampleCount = 5,
                    currency = "GBP",
                ),
            ),
        )

        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            explicitNulls = false
            encodeDefaults = true
        }

        val encoded = json.encodeToString(SyncPayload.serializer(), payload)
        val decoded = json.decodeFromString(SyncPayload.serializer(), encoded)

        assertEquals(payload, decoded)
        assertFalse(encoded.contains("tmdbApiKey", ignoreCase = true))
        assertFalse(encoded.contains("omdbApiKey", ignoreCase = true))
        assertFalse(encoded.contains("ebayClient", ignoreCase = true))
    }
}
