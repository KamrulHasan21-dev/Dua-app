package com.example.worker

import android.content.Context
import androidx.work.Configuration
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.AdaptiveDuaApplication
import com.example.domain.model.ContextTimeSlot
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Schedules background wakeups strictly at the next time-scene boundary
 * (05:00 MORNING, 12:00 AFTERNOON, 17:00 EVENING, 21:00 NIGHT) so the app
 * sets the exact Dua for the current time automatically without random auto-refreshing.
 */
object TimeSceneScheduler {
    const val TIME_SCENE_WORK_NAME = "adaptive_dua_time_scene_transition"

    private fun getWorkManager(context: Context): WorkManager {
        val appCtx = context.applicationContext
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(appCtx, Configuration.Builder().build())
        }
        return WorkManager.getInstance(appCtx)
    }

    fun scheduleNextTransition(
        context: Context,
        calendar: Calendar = Calendar.getInstance(),
        policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE,
    ) {
        val delayMs = ContextTimeSlot.nextTransitionDelayMs(calendar)
        val request = OneTimeWorkRequestBuilder<TimeSceneTransitionWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .build()

        getWorkManager(context).enqueueUniqueWork(
            TIME_SCENE_WORK_NAME,
            policy,
            request,
        )
    }

    fun cancel(context: Context) {
        getWorkManager(context).cancelUniqueWork(TIME_SCENE_WORK_NAME)
    }
}

/**
 * Runs in the background at each time-scene boundary (morning/afternoon/evening/night),
 * sets the specific Dua for the new time scene, refreshes widgets, and queues the next boundary.
 */
class TimeSceneTransitionWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? AdaptiveDuaApplication ?: return Result.success()
        try {
            app.timeSceneRepository.resolveAndApplyTimeScene(
                appContext = applicationContext,
                forceRefresh = true,
                allowWidgetUpdate = true,
            )
        } catch (_: Exception) {
            // Still reschedule next boundary so transitions never stall permanently.
        } finally {
            TimeSceneScheduler.scheduleNextTransition(
                context = applicationContext,
                policy = ExistingWorkPolicy.REPLACE,
            )
        }
        return Result.success()
    }
}
