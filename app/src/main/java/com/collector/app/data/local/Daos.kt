package com.collector.app.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** A title together with its (non-deleted) copies. */
data class TitleWithItems(
    @Embedded val title: TitleEntity,
    @Relation(parentColumn = "key", entityColumn = "titleKey")
    val allItems: List<CollectionItemEntity>,
) {
    val items: List<CollectionItemEntity> get() = allItems.filter { !it.deleted }
    val owned: List<CollectionItemEntity> get() = items.filter { it.status == ItemStatus.OWNED }
    val wishlist: List<CollectionItemEntity> get() = items.filter { it.status == ItemStatus.WISHLIST }
}

@Dao
interface TitleDao {
    @Upsert
    suspend fun upsert(title: TitleEntity)

    @Query("SELECT * FROM titles WHERE `key` = :key")
    suspend fun get(key: String): TitleEntity?

    @Query("SELECT * FROM titles WHERE `key` = :key")
    fun observe(key: String): Flow<TitleEntity?>

    @Transaction
    @Query("SELECT * FROM titles WHERE `key` = :key")
    fun observeWithItems(key: String): Flow<TitleWithItems?>

    @Transaction
    @Query(
        """SELECT * FROM titles WHERE `key` IN
           (SELECT DISTINCT titleKey FROM collection_items WHERE deleted = 0 AND status = :status)"""
    )
    fun observeByStatus(status: ItemStatus): Flow<List<TitleWithItems>>

    @Query("SELECT * FROM titles")
    suspend fun all(): List<TitleEntity>

    @Query("SELECT * FROM seasons WHERE titleKey = :key ORDER BY seasonNumber")
    fun observeSeasons(key: String): Flow<List<SeasonEntity>>

    @Query("DELETE FROM seasons WHERE titleKey = :key")
    suspend fun clearSeasons(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSeasons(seasons: List<SeasonEntity>)

    @Query("SELECT * FROM credits WHERE titleKey = :key ORDER BY `order`")
    fun observeCredits(key: String): Flow<List<CreditEntity>>

    @Query("DELETE FROM credits WHERE titleKey = :key")
    suspend fun clearCredits(key: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCredits(credits: List<CreditEntity>)

    /** Keys of titles in the collection (owned or wishlist) the given person is credited on. */
    @Query(
        """SELECT DISTINCT c.titleKey FROM credits c
           JOIN collection_items i ON i.titleKey = c.titleKey AND i.deleted = 0
           WHERE c.personId = :personId"""
    )
    suspend fun collectedKeysForPerson(personId: Int): List<String>

    @Query(
        """SELECT * FROM titles WHERE `key` IN (SELECT DISTINCT titleKey FROM collection_items WHERE deleted = 0)
           AND (detailsFetchedAt < :before OR ratingsFetchedAt < :before)"""
    )
    suspend fun staleCollected(before: Long): List<TitleEntity>
}

@Dao
interface CollectionDao {
    @Upsert
    suspend fun upsert(item: CollectionItemEntity)

    @Upsert
    suspend fun upsertAll(items: List<CollectionItemEntity>)

    @Query("SELECT * FROM collection_items WHERE id = :id")
    suspend fun get(id: String): CollectionItemEntity?

    @Query("SELECT * FROM collection_items WHERE id = :id")
    fun observe(id: String): Flow<CollectionItemEntity?>

    @Query("SELECT * FROM collection_items WHERE barcode = :barcode AND deleted = 0")
    suspend fun findByBarcode(barcode: String): List<CollectionItemEntity>

    @Query("SELECT * FROM collection_items WHERE titleKey = :key AND deleted = 0")
    suspend fun forTitle(key: String): List<CollectionItemEntity>

    /** Everything including tombstones – used for sync. */
    @Query("SELECT * FROM collection_items")
    suspend fun allIncludingDeleted(): List<CollectionItemEntity>

    @Query("SELECT * FROM collection_items WHERE deleted = 0")
    fun observeAll(): Flow<List<CollectionItemEntity>>

    @Query("SELECT COUNT(*) FROM collection_items WHERE deleted = 0 AND status = 'OWNED'")
    fun observeOwnedCount(): Flow<Int>

    @Query("SELECT DISTINCT location FROM collection_items WHERE deleted = 0 AND location IS NOT NULL AND location != ''")
    fun observeDistinctLocations(): Flow<List<String>>

    @Query("UPDATE collection_items SET location = :newName, updatedAt = :now WHERE location = :oldName AND deleted = 0")
    suspend fun renameShelfLocation(oldName: String, newName: String, now: Long)

    @Query("UPDATE collection_items SET location = NULL, updatedAt = :now WHERE location = :name AND deleted = 0")
    suspend fun clearShelfLocation(name: String, now: Long)

    @Query("SELECT * FROM collection_items WHERE deleted = 0 AND status = :status")
    suspend fun byStatus(status: ItemStatus): List<CollectionItemEntity>
}

@Dao
interface ShelfDao {
    @Query("SELECT * FROM shelves ORDER BY sortOrder, createdAt")
    fun observeAll(): Flow<List<ShelfEntity>>

    @Query("SELECT * FROM shelves ORDER BY sortOrder, createdAt")
    suspend fun all(): List<ShelfEntity>

    @Upsert
    suspend fun upsert(shelf: ShelfEntity)

    @Upsert
    suspend fun upsertAll(shelves: List<ShelfEntity>)

    @Query("DELETE FROM shelves WHERE name = :name")
    suspend fun delete(name: String)
}

@Dao
interface TagDao {
    @Query("SELECT * FROM custom_tags ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<TagEntity>>

    @Query("SELECT * FROM custom_tags ORDER BY name COLLATE NOCASE")
    suspend fun all(): List<TagEntity>

    @Upsert
    suspend fun upsert(tag: TagEntity)

    @Upsert
    suspend fun upsertAll(tags: List<TagEntity>)

    @Query("DELETE FROM custom_tags WHERE name = :name")
    suspend fun delete(name: String)
}

@Dao
interface PriceHistoryDao {
    @Upsert
    suspend fun upsert(point: PricePointEntity)

    @Upsert
    suspend fun upsertAll(points: List<PricePointEntity>)

    @Query("SELECT * FROM price_history WHERE itemId = :itemId ORDER BY dayKey ASC")
    fun observeForItem(itemId: String): Flow<List<PricePointEntity>>

    @Query("SELECT * FROM price_history WHERE itemId IN (:itemIds) ORDER BY dayKey ASC")
    fun observeForItems(itemIds: List<String>): Flow<List<PricePointEntity>>

    @Query("SELECT * FROM price_history ORDER BY dayKey ASC")
    fun observeAll(): Flow<List<PricePointEntity>>

    @Query("SELECT * FROM price_history ORDER BY dayKey ASC")
    suspend fun all(): List<PricePointEntity>

    @Query("SELECT * FROM price_history WHERE itemId = :itemId ORDER BY dayKey DESC LIMIT 1")
    suspend fun latestForItem(itemId: String): PricePointEntity?
}

@Dao
interface BarcodeDao {
    @Upsert
    suspend fun upsert(entry: BarcodeCacheEntity)

    @Query("SELECT * FROM barcode_cache WHERE barcode = :barcode")
    suspend fun get(barcode: String): BarcodeCacheEntity?
}
