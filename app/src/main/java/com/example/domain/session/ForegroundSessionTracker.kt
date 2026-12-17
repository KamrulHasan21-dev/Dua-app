package com.example.domain.session

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.example.data.local.db.UsageEventType
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ForegroundTransitionOutcome(
    val sessionId: Long,
    val wasGenuineTransition: Boolean,
    val updatedDuaId: String? = null,
    val skippedReason: String? = null,
)

/**
 * Tracks genuine background-to-foreground transitions across Activities without triggering
 * duplicate updates on Activity rotation / recreation or repeated navigation within a session.
 */
class ForegroundSessionTracker(
    private val appContext: android.content.Context,
    private val prefsRepo: UserPreferencesRepository,
    private val duaRepository: DuaRepository,
    private val recommendationRepository: RecommendationRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : Application.ActivityLifecycleCallbacks {

    private var startedActivityCount = 0
    private var isConfigChangeInProgress = false
    private var activeSessionId = 0L
    private var lastProcessedSessionId = 0L
    private val transitionMutex = Mutex()

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityStarted(activity: Activity) {
        val wasInBackground = startedActivityCount == 0 && !isConfigChangeInProgress
        startedActivityCount++
        isConfigChangeInProgress = false

        if (wasInBackground) {
            val nextSessionId = System.currentTimeMillis().coerceAtLeast(activeSessionId + 1L)
            activeSessionId = nextSessionId
            scope.launch {
                onGenuineForegroundTransition(nextSessionId)
            }
        }
    }

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivityStopped(activity: Activity) {
        isConfigChangeInProgress = activity.isChangingConfigurations
        startedActivityCount = (startedActivityCount - 1).coerceAtLeast(0)
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit

    /**
     * Executes app-open randomization & widget refresh at most once per unique foreground session.
     * Callable directly in tests to simulate deterministic foreground transitions.
     */
    suspend fun onGenuineForegroundTransition(sessionId: Long): ForegroundTransitionOutcome =
        transitionMutex.withLock {
            val persistedSessionId = prefsRepo.getAppBehaviorSnapshot().lastForegroundSessionId
            if (sessionId <= lastProcessedSessionId || sessionId <= persistedSessionId) {
                return@withLock ForegroundTransitionOutcome(
                    sessionId = sessionId,
                    wasGenuineTransition = false,
                    skippedReason = "DUPLICATE_SESSION",
                )
            }

            lastProcessedSessionId = sessionId
            prefsRepo.updateLastForegroundSessionId(sessionId)

            val behavior = prefsRepo.getAppBehaviorSnapshot()
            duaRepository.logUsageEvent(eventType = UsageEventType.OPEN_APP)

            if (!behavior.changeDuaOnAppOpen) {
                return@withLock ForegroundTransitionOutcome(
                    sessionId = sessionId,
                    wasGenuineTransition = true,
                    skippedReason = "FEATURE_DISABLED",
                )
            }

            val result = recommendationRepository.handleAppOpenRefresh()
            WidgetUpdater.updateAllWidgets(appContext)
            ForegroundTransitionOutcome(
                sessionId = sessionId,
                wasGenuineTransition = true,
                updatedDuaId = result?.dua?.id,
            )
        }

    fun currentSessionState(): Pair<Int, Long> = startedActivityCount to activeSessionId
}
