package com.collector.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TitleEntity::class,
        SeasonEntity::class,
        CreditEntity::class,
        CollectionItemEntity::class,
        BarcodeCacheEntity::class,
        ShelfEntity::class,
        TagEntity::class,
        PricePointEntity::class,
    ],
    version = 4,
    exportSchema = true,
)
abstract class CollectorDatabase : RoomDatabase() {
    abstract fun titleDao(): TitleDao
    abstract fun collectionDao(): CollectionDao
    abstract fun barcodeDao(): BarcodeDao
    abstract fun shelfDao(): ShelfDao
    abstract fun tagDao(): TagDao
    abstract fun priceHistoryDao(): PriceHistoryDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `shelves` (`name` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`name`))",
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `collection_items` ADD COLUMN `tags` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_tags` (`name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`name`))",
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `price_history` (`id` TEXT NOT NULL, `itemId` TEXT NOT NULL, `dayKey` TEXT NOT NULL, `recordedAt` INTEGER NOT NULL, `medianPrice` REAL NOT NULL, `lowPrice` REAL NOT NULL, `highPrice` REAL NOT NULL, `sampleCount` INTEGER NOT NULL, `currency` TEXT NOT NULL, `source` TEXT NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_price_history_itemId` ON `price_history` (`itemId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_price_history_recordedAt` ON `price_history` (`recordedAt`)")
            }
        }
    }
}
