package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.example.AdaptiveDuaApplication
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.repository.RecommendationRepository
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

data class UnlockEvaluationResult(
    val evaluated: Boolean,
    val duaId: String? = null,
    val source: String? = null,
    val skippedReason: String? = null,
)

class DeviceUnlockReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent?.action != Intent.ACTION_USER_PRESENT) return

        val nowElapsed = SystemClock.elapsedRealtime()
        synchronized(lock) {
            if (isProcessingUnlock || (lastHandledElapsedMs >= 0L && nowElapsed - lastHandledElapsedMs < DEDUP_WINDOW_MS)) {
                return
            }
            isProcessingUnlock = true
            lastHandledElapsedMs = nowElapsed
        }

        val app = context.applicationContext as? AdaptiveDuaApplication
        if (app == null) {
            synchronized(lock) { isProcessingUnlock = false }
            return
        }
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                evaluateOnUnlock(
                    appContext = app,
                    prefsRepo = app.prefsRepository,
                    recommendationRepo = app.recommendationRepository,
                    updateWidget = true,
                )
            } catch (_: Exception) {
                // Keep unlock handling fail-safe without impacting user experience
            } finally {
                synchronized(lock) {
                    isProcessingUnlock = false
                }
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val DEDUP_WINDOW_MS = 4_000L
        private val lock = Any()

        @Volatile
        private var lastHandledElapsedMs: Long = -1L

        @Volatile
        private var isProcessingUnlock: Boolean = false

        suspend fun evaluateOnUnlock(
            appContext: Context,
            prefsRepo: UserPreferencesRepository,
            recommendationRepo: RecommendationRepository,
            calendar: Calendar = Calendar.getInstance(),
            updateWidget: Boolean = true,
        ): UnlockEvaluationResult {
            val behavior = prefsRepo.getAppBehaviorSnapshot()
            if (!behavior.refreshOnDeviceUnlock) {
                return UnlockEvaluationResult(
                    evaluated = false,
                    skippedReason = "UNLOCK_REFRESH_DISABLED",
                )
            }
            val result = recommendationRepo.handleDeviceUnlockRefresh(calendar = calendar)
            if (updateWidget) {
                WidgetUpdater.updateAllWidgets(appContext)
            }
            return UnlockEvaluationResult(
                evaluated = true,
                duaId = result?.dua?.id,
                source = result?.source,
            )
        }
    }
}
