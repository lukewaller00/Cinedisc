package com.collector.app.data.sync

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

data class LocalBackupSummary(
    val fileName: String,
    val itemCount: Int,
    val recordedAt: Long,
)

object LocalBackupFiles {
    private val dateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm")

    fun datedFileName(nowMillis: Long = System.currentTimeMillis(), includeTime: Boolean = false): String {
        val localDateTime = Instant.ofEpochMilli(nowMillis).atZone(ZoneId.systemDefault())
        val stamp = if (includeTime) dateTimeFormatter.format(localDateTime) else dateFormatter.format(localDateTime)
        return "collector-backup-$stamp.json"
    }
}

internal object BackupValidation {
    const val MAX_BACKUP_BYTES = 25 * 1024 * 1024
    const val MAX_SUPPORTED_SCHEMA_VERSION = 1

    fun readBoundedBytes(input: InputStream, maxBytes: Int = MAX_BACKUP_BYTES): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Backup file is too large (max ${maxBytes / (1024 * 1024)} MB)")
            }
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }
}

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

    private fun decode(bytes: ByteArray): SyncPayload {
        require(bytes.size <= BackupValidation.MAX_BACKUP_BYTES) {
            "Backup file is too large (max ${BackupValidation.MAX_BACKUP_BYTES / (1024 * 1024)} MB)"
        }
        val payload = json.decodeFromString(SyncPayload.serializer(), bytes.decodeToString())
        require(payload.schemaVersion in 1..BackupValidation.MAX_SUPPORTED_SCHEMA_VERSION) {
            "Unsupported backup schema version: ${payload.schemaVersion}"
        }
        return payload.copy(
            items = payload.items.filter { it.id.isNotBlank() && it.titleKey.isNotBlank() },
            titles = payload.titles.filter { it.key.isNotBlank() },
            shelves = payload.shelves.filter { it.name.isNotBlank() },
            customTags = payload.customTags.filter { it.name.isNotBlank() },
            priceHistory = payload.priceHistory.filter { it.id.isNotBlank() && it.itemId.isNotBlank() },
        )
    }

    private fun encode(p: SyncPayload): ByteArray = json.encodeToString(SyncPayload.serializer(), p).encodeToByteArray()

    /** Two-way sync with the given provider (Google Drive by default). */
    suspend fun sync(provider: CloudSyncProvider = drive): SyncState = mutex.withLock {
        _state.value = SyncState.Running
        val result = try {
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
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

    private fun writeBytesToUri(uri: Uri, bytes: ByteArray) {
        val resolver = context.contentResolver
        val stream = try {
            resolver.openOutputStream(uri, "wt")
        } catch (_: UnsupportedOperationException) {
            null
        } ?: resolver.openOutputStream(uri, "w")
            ?: error("Couldn't open file for writing")
        stream.use { it.write(bytes) }
    }

    private suspend fun writeSnapshotToUri(uri: Uri): SyncPayload {
        val snap = snapshot()
        try {
            writeBytesToUri(uri, encode(snap))
        } catch (e: SecurityException) {
            throw IllegalStateException("Backup file access was lost — please choose your backup file again.", e)
        }
        return snap
    }

    private suspend fun importBytes(bytes: ByteArray): ImportSummary {
        val remote = decode(bytes)
        val local = snapshot()
        val merge = SyncMerger.merge(local.items, remote.items)
        val titles = SyncMerger.mergeTitles(local.titles, remote.titles)
        val shelves = SyncMerger.mergeShelves(local.shelves, remote.shelves)
        val tags = SyncMerger.mergeTags(local.customTags, remote.customTags)
        val prices = SyncMerger.mergePriceHistory(local.priceHistory, remote.priceHistory)
        val localIds = local.items.map { it.id }.toSet()
        applyLocal(merge.localChanges, titles, shelves, tags, prices)
        return ImportSummary(
            added = merge.localChanges.count { it.id !in localIds },
            updated = merge.localChanges.count { it.id in localIds },
        )
    }

    private fun resolveDisplayName(uri: Uri): String {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
            }
        }.getOrNull()
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
            ?: "collector-backup.json"
    }

    /** Writes a backup file to any SAF location (local storage, Dropbox, OneDrive, Drive…). */
    suspend fun exportTo(uri: Uri) = mutex.withLock {
        withContext(Dispatchers.IO) {
            writeSnapshotToUri(uri)
            Unit
        }
    }

    /** Merges a backup file into the local library (non-destructive, last-writer-wins). */
    suspend fun importFrom(uri: Uri): ImportSummary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val bytes = try {
                context.contentResolver.openInputStream(uri)?.use { BackupValidation.readBoundedBytes(it) }
                    ?: error("Couldn't open file")
            } catch (e: SecurityException) {
                throw IllegalStateException("Backup file access was lost — please choose your backup file again.", e)
            }
            importBytes(bytes)
        }
    }

    /**
     * Saves a dated JSON backup directly into Downloads/CollectorApp without needing storage
     * permissions on Android 10+ (API 29+).
     */
    suspend fun saveBackupCopyToDownloads(): LocalBackupSummary = mutex.withLock {
        withContext(Dispatchers.IO) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                throw UnsupportedOperationException("Direct Downloads save requires Android 10 or newer")
            }
            val now = System.currentTimeMillis()
            val fileName = LocalBackupFiles.datedFileName(nowMillis = now, includeTime = true)
            val snap = snapshot()
            val bytes = encode(snap)
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/json")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/CollectorApp")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Couldn't create backup file in Downloads")
            try {
                resolver.openOutputStream(itemUri, "w")?.use { it.write(bytes) }
                    ?: error("Couldn't write backup file to Downloads")
                val clearPending = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                resolver.update(itemUri, clearPending, null, null)
            } catch (t: Throwable) {
                runCatching { resolver.delete(itemUri, null, null) }
                throw t
            }
            settings.setLastLocalBackupAt(now)
            LocalBackupSummary(
                fileName = "Downloads/CollectorApp/$fileName",
                itemCount = snap.items.count { !it.deleted },
                recordedAt = now,
            )
        }
    }

    /** Links a persistent SAF document URI for one-tap and automatic offline device backups. */
    suspend fun linkLocalBackupFile(
        uri: Uri,
        mergeExistingFirst: Boolean,
    ): Pair<LocalBackupSummary, ImportSummary?> = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val name = resolveDisplayName(uri)
            val imported = if (mergeExistingFirst) {
                val existingBytes = try {
                    context.contentResolver.openInputStream(uri)?.use { BackupValidation.readBoundedBytes(it) }
                } catch (e: SecurityException) {
                    throw IllegalStateException("Couldn't read selected backup file.", e)
                }
                if (existingBytes != null && existingBytes.isNotEmpty()) {
                    importBytes(existingBytes)
                } else {
                    null
                }
            } else {
                null
            }
            val snap = writeSnapshotToUri(uri)
            val now = System.currentTimeMillis()
            settings.setLocalBackupFile(uri.toString(), name)
            settings.setAutoLocalBackup(true)
            settings.setLastLocalBackupAt(now)
            LocalBackupSummary(
                fileName = name,
                itemCount = snap.items.count { !it.deleted },
                recordedAt = now,
            ) to imported
        }
    }

    /** Overwrites the currently linked device backup file with the latest library snapshot. */
    suspend fun backupToLinkedFile(): LocalBackupSummary = mutex.withLock {
        withContext(Dispatchers.IO) {
            val prefs = settings.current()
            val uri = prefs.localBackupUri?.let(Uri::parse) ?: error("No device backup file linked")
            val snap = writeSnapshotToUri(uri)
            val now = System.currentTimeMillis()
            settings.setLastLocalBackupAt(now)
            LocalBackupSummary(
                fileName = prefs.localBackupName ?: resolveDisplayName(uri),
                itemCount = snap.items.count { !it.deleted },
                recordedAt = now,
            )
        }
    }

    /** Merges the linked device backup file back into the local database. */
    suspend fun restoreFromLinkedFile(): ImportSummary {
        val uri = settings.current().localBackupUri?.let(Uri::parse) ?: error("No device backup file linked")
        return importFrom(uri)
    }

    suspend fun unlinkLocalBackupFile() {
        val raw = settings.current().localBackupUri
        if (!raw.isNullOrBlank()) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(raw),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
        }
        settings.setLocalBackupFile(null, null)
    }
}
