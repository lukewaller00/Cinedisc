package com.collector.app.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.collector.app.data.repository.MissingEbayKeysException
import com.collector.app.data.repository.PricingRepository
import com.collector.app.data.settings.SettingsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@HiltWorker
class PriceRefreshWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val pricing: PricingRepository,
    private val settings: SettingsRepository,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val prefs = settings.current()
        if (!prefs.autoRefreshPrices || !prefs.hasEbayKeys) return Result.success()
        return try {
            val res = pricing.refreshAllOwned(skipIfUpdatedToday = true)
            if (res.total > 0 && res.updated == 0 && res.failed == res.total && runAttemptCount < 2) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (_: MissingEbayKeysException) {
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }
}

@Singleton
class PriceRefreshScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val wm get() = WorkManager.getInstance(context)

    fun scheduleWeekly(enabled: Boolean) {
        if (!enabled) {
            wm.cancelUniqueWork(WEEKLY_PRICE_REFRESH)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()
        val req = PeriodicWorkRequestBuilder<PriceRefreshWorker>(7, TimeUnit.DAYS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
            .build()
        wm.enqueueUniquePeriodicWork(WEEKLY_PRICE_REFRESH, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    companion object {
        private const val WEEKLY_PRICE_REFRESH = "weekly_price_refresh"
    }
}
