package com.example.worker

import android.content.Context
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.domain.recommendation.BackgroundIntervalEngine
import java.util.concurrent.TimeUnit

object WidgetRefreshScheduler {
    private const val PERIODIC_WORK_NAME = "adaptive_dua_periodic_widget_refresh"
    private const val ADAPTIVE_ONE_TIME_NAME = "adaptive_dua_random_interval_refresh"
    private const val UMMAH_API_SYNC_WORK_NAME = "adaptive_dua_ummah_api_sync"

    private fun getWorkManager(context: Context): WorkManager {
        val appCtx = context.applicationContext
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(appCtx, Configuration.Builder().build())
        }
        return WorkManager.getInstance(appCtx)
    }

    fun ensurePeriodicScheduled(context: Context, intervalMinutes: Int) {
        val safeMinutes = intervalMinutes.toLong()
            .coerceAtLeast(BackgroundIntervalEngine.MIN_WORKMANAGER_INTERVAL_MINUTES)
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
            safeMinutes,
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()

        getWorkManager(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }

    fun ensureUmmahApiSyncScheduled(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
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

    fun updatePeriodicInterval(context: Context, intervalMinutes: Int) {
        val safeMinutes = intervalMinutes.toLong()
            .coerceAtLeast(BackgroundIntervalEngine.MIN_WORKMANAGER_INTERVAL_MINUTES)
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
            safeMinutes,
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()

        getWorkManager(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun scheduleAdaptiveOneTimeRefresh(context: Context, delayMinutes: Long) {
        val safeDelay = delayMinutes.coerceAtLeast(BackgroundIntervalEngine.MIN_WORKMANAGER_INTERVAL_MINUTES)
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = OneTimeWorkRequestBuilder<WidgetUpdateWorker>()
            .setInitialDelay(safeDelay, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()

        getWorkManager(context).enqueueUniqueWork(
            ADAPTIVE_ONE_TIME_NAME,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }
}
