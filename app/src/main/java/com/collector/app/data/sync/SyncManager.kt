package com.collector.app.data.sync

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.collector.app.data.local.CollectionDao
import com.collector.app.data.local.CollectionItemEntity
import com.collector.app.data.local.CollectorDatabase
import com.collector.app.data.local.PriceHistoryDao
import com.collector.app.data.local.PricePointEntity
import com.collector.app.data.local.ShelfDao
import com.collector.app.data.local.ShelfEntity
import com.collector.app.data.local.TagDao
import com.collector.app.data.local.TagEntity
import com.collector.app.data.local.TitleDao
import com.collector.app.data.local.TitleEntity
import com.collector.app.data.settings.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

sealed interface SyncState {
    data object Idle : SyncState
    data object Running : SyncState
    data class Success(val at: Long, val pulled: Int, val pushed: Boolean) : SyncState
    data class Error(val message: String, val needsConsent: Boolean = false) : SyncState
}

data class ImportSummary(val added: Int, val updated: Int)

@Singleton
class SyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CollectorDatabase,
    private val collectionDao: CollectionDao,
    private val titleDao: TitleDao,
    private val shelfDao: ShelfDao,
    private val tagDao: TagDao,
    private val priceHistoryDao: PriceHistoryDao,
    private val drive: GoogleDriveSyncProvider,
    private val settings: SettingsRepository,
    private val json: Json,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<SyncState>(SyncState.Idle)
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private suspend fun snapshot(): SyncPayload = SyncPayload(
        items = SyncMerger.pruneTombstones(collectionDao.allIncludingDeleted(), System.currentTimeMillis()),
        titles = titleDao.all(),
        shelves = shelfDao.all(),
        customTags = tagDao.all(),
        priceHistory = priceHistoryDao.all(),
    )

    private fun decode(bytes: ByteArray): SyncPayload = json.decodeFromString(SyncPayload.serializer(), bytes.decodeToString())
    private fun encode(p: SyncPayload): ByteArray = json.encodeToString(SyncPayload.serializer(), p).encodeToByteArray()

    /** Two-way sync with the given provider (Google Drive by default). */
    suspend fun sync(provider: CloudSyncProvider = drive): SyncState = mutex.withLock {
        _state.value = SyncState.Running
        val result = runCatching {
            withContext(Dispatchers.IO) {
                val remote = provider.download()?.let(::decode)
                val local = snapshot()
                val merge = SyncMerger.merge(local.items, remote?.items.orEmpty())
                val titles = SyncMerger.mergeTitles(local.titles, remote?.titles.orEmpty())
                val shelves = SyncMerger.mergeShelves(local.shelves, remote?.shelves.orEmpty())
                val tags = SyncMerger.mergeTags(local.customTags, remote?.customTags.orEmpty())
                val prices = SyncMerger.mergePriceHistory(local.priceHistory, remote?.priceHistory.orEmpty())
                applyLocal(merge.localChanges, titles, shelves, tags, prices)
                val shouldUpload = remote == null ||
                    merge.remoteChanged ||
                    titles.size != remote.titles.size ||
                    shelves.size != remote.shelves.size ||
                    tags.size != remote.customTags.size ||
                    prices.size != remote.priceHistory.size
                if (shouldUpload) {
                    provider.upload(
                        encode(
                            SyncPayload(
                                items = merge.merged,
                                titles = titles,
                                shelves = shelves,
                                customTags = tags,
                                priceHistory = prices,
                            ),
                        ),
                    )
                }
                val now = System.currentTimeMillis()
                settings.setLastSync(now)
                SyncState.Success(now, merge.localChanges.size, shouldUpload)
            }
        }.getOrElse { e ->
            SyncState.Error(e.message ?: e.javaClass.simpleName, needsConsent = e is ConsentRequiredException)
        }
        _state.value = result
        result
    }

    private suspend fun applyLocal(
        items: List<CollectionItemEntity>,
        titles: List<TitleEntity>,
        shelves: List<ShelfEntity>,
        tags: List<TagEntity>,
        prices: List<PricePointEntity>,
    ) {
        db.withTransaction {
            // Titles first so items always reference known metadata.
            titles.forEach { t ->
                val local = titleDao.get(t.key)
                if (local == null || t.detailsFetchedAt > local.detailsFetchedAt) titleDao.upsert(t)
            }
            if (shelves.isNotEmpty()) shelfDao.upsertAll(shelves)
            if (tags.isNotEmpty()) tagDao.upsertAll(tags)
            if (items.isNotEmpty()) collectionDao.upsertAll(items)
            if (prices.isNotEmpty()) priceHistoryDao.upsertAll(prices)
        }
    }

    /** Writes a backup file to any SAF location (local storage, Dropbox, OneDrive, Drive…). */
    suspend fun exportTo(uri: Uri) = withContext(Dispatchers.IO) {
        val bytes = encode(snapshot())
        context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
            ?: error("Couldn't open file for writing")
    }

    /** Merges a backup file into the local library (non-destructive, last-writer-wins). */
    suspend fun importFrom(uri: Uri): ImportSummary = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Couldn't open file")
        val remote = decode(bytes)
        val local = snapshot()
        val merge = SyncMerger.merge(local.items, remote.items)
        val titles = SyncMerger.mergeTitles(local.titles, remote.titles)
        val shelves = SyncMerger.mergeShelves(local.shelves, remote.shelves)
        val tags = SyncMerger.mergeTags(local.customTags, remote.customTags)
        val prices = SyncMerger.mergePriceHistory(local.priceHistory, remote.priceHistory)
        val localIds = local.items.map { it.id }.toSet()
        applyLocal(merge.localChanges, titles, shelves, tags, prices)
        ImportSummary(
            added = merge.localChanges.count { it.id !in localIds },
            updated = merge.localChanges.count { it.id in localIds },
        )
    }
}
