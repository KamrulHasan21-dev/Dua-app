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
    const val ROTATION_WORK_NAME = "dua_rotation"
    const val LEGACY_PERIODIC_WORK_NAME = "adaptive_dua_periodic_widget_refresh"
    const val LEGACY_ONE_TIME_WORK_NAME = "adaptive_dua_random_interval_refresh"
    const val UMMAH_API_SYNC_WORK_NAME = "adaptive_dua_ummah_api_sync"

    const val ROTATION_INTERVAL_MINUTES = 20L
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

    fun scheduleRotation(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
            ROTATION_INTERVAL_MINUTES,
            TimeUnit.MINUTES,
            ROTATION_FLEX_MINUTES,
            TimeUnit.MINUTES,
        )
            .setConstraints(constraints)
            .build()

        getWorkManager(context).enqueueUniquePeriodicWork(
            ROTATION_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun ensureRotationIfWidgetsExist(context: Context) {
        cancelLegacyWork(context)
        if (WidgetPinHelper.getActiveWidgetCount(context) > 0) {
            scheduleRotation(context)
        }
    }

    fun cancelRotation(context: Context) {
        getWorkManager(context).cancelUniqueWork(ROTATION_WORK_NAME)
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
}

