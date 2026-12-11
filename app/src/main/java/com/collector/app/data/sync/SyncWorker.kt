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

@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {
    private val wm get() = WorkManager.getInstance(context)

    private val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Debounced push after local edits, if auto-sync is on. */
    suspend fun onLocalChange() {
        val s = settings.current()
        if (!s.autoSync || s.driveAccountEmail == null) return
        val req = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInitialDelay(30, TimeUnit.SECONDS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.REPLACE, req)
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
    }
}
