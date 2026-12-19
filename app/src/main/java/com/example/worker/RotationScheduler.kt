package com.example.worker

import android.content.Context
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.AdaptiveDuaApplication
import com.example.data.local.prefs.UserPreferencesRepository
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

/**
 * Single scheduling entrypoint for the low-battery offline widget rotation work.
 * Always enqueues the unique periodic work "dua_rotation" with ExistingPeriodicWorkPolicy.UPDATE.
 */
object RotationScheduler {
    const val ROTATION_WORK_NAME = "dua_rotation"
    const val MIN_INTERVAL_MINUTES = 15
    const val MAX_INTERVAL_MINUTES = 1440
    const val DEFAULT_INTERVAL_MINUTES = 20

    val PRESET_INTERVALS_MINUTES = listOf(15, 20, 30, 60, 120, 360)

    fun validateIntervalMinutes(raw: Int): Int? =
        if (raw in MIN_INTERVAL_MINUTES..MAX_INTERVAL_MINUTES) raw else null

    /**
     * Formula: min(5 minutes, interval / 4).
     * Note: WorkManager enforces a minimum flex of 5 minutes internally.
     */
    fun computeFlexMinutes(intervalMinutes: Int): Long {
        val safeInterval = intervalMinutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
        return min(5L, safeInterval.toLong() / 4L).coerceAtLeast(1L)
    }

    fun computeWorkManagerFlexMinutes(intervalMinutes: Int): Long {
        val minWmFlex = TimeUnit.MILLISECONDS.toMinutes(PeriodicWorkRequest.MIN_PERIODIC_FLEX_MILLIS)
        return max(minWmFlex, computeFlexMinutes(intervalMinutes))
    }

    fun computeMinGapMs(intervalMinutes: Int): Long {
        val safeInterval = intervalMinutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
        return (safeInterval - 1L).coerceAtLeast(1L) * 60_000L
    }

    fun computeNextRotationAt(baseTimestampMs: Long, intervalMinutes: Int): Long {
        val safeInterval = intervalMinutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
        return baseTimestampMs + safeInterval.toLong() * 60_000L
    }

    private fun getWorkManager(context: Context): WorkManager {
        val appCtx = context.applicationContext
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(appCtx, Configuration.Builder().build())
        }
        return WorkManager.getInstance(appCtx)
    }

    suspend fun apply(
        context: Context,
        minutes: Int,
        prefsRepo: UserPreferencesRepository? = null,
        setByAi: Boolean? = null,
    ): Int {
        val valid = minutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
        val repo = prefsRepo ?: (context.applicationContext as? AdaptiveDuaApplication)?.prefsRepository
        repo?.saveRefreshIntervalMinutes(valid, setByAi = setByAi)
        enqueuePeriodicWork(context, valid)
        return valid
    }

    fun enqueuePeriodicWork(context: Context, minutes: Int = DEFAULT_INTERVAL_MINUTES) {
        val safeMinutes = minutes.coerceIn(MIN_INTERVAL_MINUTES, MAX_INTERVAL_MINUTES)
        val flexMinutes = computeWorkManagerFlexMinutes(safeMinutes)
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()
        val request = PeriodicWorkRequestBuilder<WidgetUpdateWorker>(
            safeMinutes.toLong(),
            TimeUnit.MINUTES,
            flexMinutes,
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
}
