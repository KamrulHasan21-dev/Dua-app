package com.example.worker

import android.content.Context
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.widget.WidgetPinHelper
import java.util.concurrent.TimeUnit

object WidgetRefreshScheduler {
    const val ROTATION_WORK_NAME = RotationScheduler.ROTATION_WORK_NAME
    const val LEGACY_PERIODIC_WORK_NAME = "adaptive_dua_periodic_widget_refresh"
    const val LEGACY_ONE_TIME_WORK_NAME = "adaptive_dua_random_interval_refresh"
    const val UMMAH_API_SYNC_WORK_NAME = "adaptive_dua_ummah_api_sync"
    const val WEEKLY_CATALOG_SYNC_WORK_NAME = "adaptive_dua_weekly_catalog_sync"

    const val ROTATION_INTERVAL_MINUTES = RotationScheduler.DEFAULT_INTERVAL_MINUTES.toLong()
    const val ROTATION_FLEX_MINUTES = 5L

    private fun getWorkManager(context: Context): WorkManager {
        val appCtx = context.applicationContext
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(appCtx, Configuration.Builder().build())
        }
        return WorkManager.getInstance(appCtx)
    }

    fun cancelLegacyWork(context: Context) {
        val wm = getWorkManager(context)
        wm.cancelUniqueWork(LEGACY_PERIODIC_WORK_NAME)
        wm.cancelUniqueWork(LEGACY_ONE_TIME_WORK_NAME)
    }

    fun scheduleRotation(
        context: Context,
        intervalMinutes: Int = RotationScheduler.DEFAULT_INTERVAL_MINUTES,
        policy: ExistingPeriodicWorkPolicy = ExistingPeriodicWorkPolicy.UPDATE,
    ) {
        RotationScheduler.enqueuePeriodicWork(context, intervalMinutes, policy)
    }

    fun ensureRotationIfWidgetsExist(context: Context, intervalMinutes: Int = RotationScheduler.DEFAULT_INTERVAL_MINUTES) {
        cancelLegacyWork(context)
        // Random periodic auto-refresh is replaced by exact time-scene transitions
        // (05:00 MORNING, 12:00 AFTERNOON, 17:00 EVENING, 21:00 NIGHT).
        cancelRotation(context)
        TimeSceneScheduler.scheduleNextTransition(
            context = context,
            policy = androidx.work.ExistingWorkPolicy.KEEP,
        )
    }

    fun cancelRotation(context: Context) {
        getWorkManager(context).cancelUniqueWork(ROTATION_WORK_NAME)
    }

    fun ensureUmmahApiSyncScheduled(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<UmmahApiSyncWorker>(
            24,
            TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .build()

        getWorkManager(context).enqueueUniquePeriodicWork(
            UMMAH_API_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun ensureWeeklyCatalogSyncScheduled(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED)
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<CatalogSyncWorker>(
            7,
            TimeUnit.DAYS,
        )
            .setConstraints(constraints)
            .build()

        getWorkManager(context).enqueueUniquePeriodicWork(
            WEEKLY_CATALOG_SYNC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

