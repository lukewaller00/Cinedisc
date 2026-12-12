package com.collector.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.collector.app.data.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val syncManager: SyncManager,
    private val settings: SettingsRepository,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val s = settings.current()
        if (s.driveAccountEmail == null) return Result.success()
        return when (val r = syncManager.sync()) {
            is SyncState.Success -> Result.success()
            is SyncState.Error -> if (r.needsConsent || runAttemptCount >= 3) Result.failure() else Result.retry()
            else -> Result.success()
        }
    }
}

@HiltWorker
class LocalBackupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val syncManager: SyncManager,
    private val settings: SettingsRepository,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val s = settings.current()
        if (!s.autoLocalBackup || !s.hasLocalBackupFile) return Result.success()
        return try {
            syncManager.backupToLinkedFile()
            Result.success()
        } catch (_: SecurityException) {
            Result.failure()
        } catch (_: IllegalStateException) {
            Result.failure()
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}

@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val wm get() = WorkManager.getInstance(context)

    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Debounced Drive push and/or offline device file backup after local edits. */
    suspend fun onLocalChange() {
        val s = settings.current()
        if (s.autoSync && s.driveAccountEmail != null) {
            val req = OneTimeWorkRequestBuilder<SyncWorker>()
                .setInitialDelay(30, TimeUnit.SECONDS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.REPLACE, req)
        }
        if (s.autoLocalBackup && s.hasLocalBackupFile) {
            val localReq = OneTimeWorkRequestBuilder<LocalBackupWorker>()
                .setInitialDelay(15, TimeUnit.SECONDS)
                .build()
            wm.enqueueUniqueWork(LOCAL_BACKUP_ONCE, ExistingWorkPolicy.REPLACE, localReq)
        }
    }

    fun cancelLocalBackup() {
        wm.cancelUniqueWork(LOCAL_BACKUP_ONCE)
    }

    fun schedulePeriodic(enabled: Boolean) {
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC)
            return
        }
        val req = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    companion object {
        private const val ONE_TIME = "sync_once"
        private const val PERIODIC = "sync_periodic"
        private const val LOCAL_BACKUP_ONCE = "local_backup_once"
    }
}
