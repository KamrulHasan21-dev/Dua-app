package com.example.data.repository

import android.content.Context
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.RecommendationSource
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiTimeSceneResponse
import com.example.domain.model.RecommendationContext
import com.example.domain.model.TimeSceneActionType
import com.example.domain.model.TimeSceneSource
import com.example.domain.model.TimeSceneState
import com.example.domain.recommendation.LocalTimeSceneEngine
import com.example.widget.WidgetUpdater
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Coordinates AI-powered time-of-day scene classification and contextual suggestions,
 * with automatic fallback to [LocalTimeSceneEngine] whenever AI is disabled, unconfigured,
 * offline, or returns an invalid response.
 *
 * Also assigns the specific verified Dua for the active time scene (unless the user
 * manually pinned a Dua or switched to MANUAL mode), replacing random periodic auto-refresh.
 */
class TimeSceneRepository(
    private val duaRepository: DuaRepository? = null,
    private val prefsRepo: UserPreferencesRepository? = null,
    private val aiProvider: AIProvider,
    private val localEngine: LocalTimeSceneEngine = LocalTimeSceneEngine(),
    private val memoryRepository: AiMemoryRepository? = null,
    private val backgroundRepository: BackgroundRepository? = null,
) {
    private var cachedScene: TimeSceneState? = null
    private var cachedHourBucket: String? = null
    private var cachedAtMs: Long = 0L

    /**
     * Returns an instant local-time scene without blocking on network.
     */
    suspend fun buildImmediateLocalScene(
        calendar: Calendar = Calendar.getInstance(),
    ): TimeSceneState {
        val duas = runCatching {
            duaRepository?.ensureSeededIfFirstLaunch()
            duaRepository?.getVerifiedDuas().orEmpty()
        }.getOrDefault(emptyList())
        return localEngine.buildLocalScene(verifiedDuas = duas, calendar = calendar)
    }

    /**
     * Resolves the active time scene using AI when available (else local clock),
     * automatically sets the specific Dua for that time scene (unless manually pinned),
     * and optionally updates home screen widgets.
     */
    suspend fun resolveAndApplyTimeScene(
        appContext: Context? = null,
        forceRefresh: Boolean = false,
        allowWidgetUpdate: Boolean = true,
        calendar: Calendar = Calendar.getInstance(),
    ): TimeSceneState {
        val state = resolveCurrentTimeScene(forceRefresh = forceRefresh, calendar = calendar)
        applySceneDuaIfUnpinned(
            state = state,
            appContext = appContext,
            allowWidgetUpdate = allowWidgetUpdate,
        )
        return state
    }

    /**
     * Immediately applies the local-time Dua for the current scene if the user has not
     * manually pinned a specific Dua. Used on cold startup so Home and Widget never
     * display a stale Dua from a different time of day.
     */
    suspend fun applyImmediateLocalSceneDua(
        appContext: Context? = null,
        allowWidgetUpdate: Boolean = true,
        calendar: Calendar = Calendar.getInstance(),
    ): TimeSceneState {
        val localState = buildImmediateLocalScene(calendar = calendar)
        applySceneDuaIfUnpinned(
            state = localState,
            appContext = appContext,
            allowWidgetUpdate = allowWidgetUpdate,
        )
        return localState
    }

    suspend fun applySceneDuaIfUnpinned(
        state: TimeSceneState,
        appContext: Context? = null,
        allowWidgetUpdate: Boolean = true,
    ): Boolean {
        val duaRepo = duaRepository ?: return false
        val prefs = prefsRepo ?: return false

        val manualPinnedId = prefs.getManualPinnedDuaIdSnapshot()
        val widgetConfig = prefs.getWidgetConfigSnapshot()
        if (manualPinnedId != null || widgetConfig.backgroundMode == BackgroundUpdateMode.MANUAL) {
            return false
        }

        val targetDuaId = state.recommendedDuaId ?: return false
        val targetDua = duaRepo.getVerifiedDuaById(targetDuaId) ?: return false
        val currentActiveId = prefs.getActiveDuaIdSnapshot()
        val sceneSource = if (state.source == TimeSceneSource.AI) {
            RecommendationSource.AI
        } else {
            RecommendationSource.LOCAL
        }
        val reason = "${state.scene.labelBn} • ${state.scene.sceneCueBn}"

        if (currentActiveId != targetDua.id) {
            prefs.setActiveDua(
                duaId = targetDua.id,
                reason = reason,
                source = sceneSource,
            )
            duaRepo.recordRecommendation(
                duaId = targetDua.id,
                timeSlot = state.scene.key,
                source = sceneSource,
                reason = reason,
            )
            backgroundRepository?.selectAndApplyBackgroundForDua(
                dua = targetDua,
                timeSlot = state.scene,
                forceChange = true,
            )
            if (allowWidgetUpdate && appContext != null) {
                WidgetUpdater.updateAllWidgets(appContext, force = true)
            }
            return true
        }
        return false
    }

    /**
     * Resolves the active time scene using AI when available, otherwise falls back
     * seamlessly to the local clock via [LocalTimeSceneEngine].
     */
    suspend fun resolveCurrentTimeScene(
        forceRefresh: Boolean = false,
        calendar: Calendar = Calendar.getInstance(),
    ): TimeSceneState {
        val duaRepo = duaRepository
        val prefs = prefsRepo
        if (duaRepo == null || prefs == null) {
            return localEngine.buildLocalScene(emptyList(), calendar)
        }

        duaRepo.ensureSeededIfFirstLaunch()
        val verifiedDuas = duaRepo.getVerifiedDuas()
        val aiSettings = prefs.getAiSettingsSnapshot()
        val decryptedKey = if (aiSettings.aiEnabled && aiSettings.isConfigured) {
            prefs.decryptApiKey(aiSettings)
        } else {
            ""
        }
        val apiConfig = if (decryptedKey.isNotBlank()) {
            AiApiConfig(
                protocol = aiSettings.protocol,
                baseUrl = aiSettings.baseUrl,
                apiKey = decryptedKey,
                modelName = aiSettings.modelName,
            )
        } else {
            null
        }
        val memoryLines = runCatching {
            memoryRepository?.getAllMemories().orEmpty().map { "${it.type}: ${it.text}" }
        }.getOrDefault(emptyList())

        return resolveWithConfig(
            verifiedDuas = verifiedDuas,
            aiEnabled = aiSettings.aiEnabled && aiSettings.isConfigured,
            apiConfig = apiConfig,
            userMemoryLines = memoryLines,
            calendar = calendar,
            forceRefresh = forceRefresh,
        )
    }

    /**
     * Pure testable resolver: tries AI if configured & cache expired (or forceRefresh=true),
     * otherwise falls back to [LocalTimeSceneEngine].
     */
    suspend fun resolveWithConfig(
        verifiedDuas: List<DuaEntity>,
        aiEnabled: Boolean,
        apiConfig: AiApiConfig?,
        userMemoryLines: List<String> = emptyList(),
        calendar: Calendar = Calendar.getInstance(),
        forceRefresh: Boolean = false,
    ): TimeSceneState {
        val nowMs = calendar.timeInMillis
        val hour = calendar.get(Calendar.HOUR_OF_DAY)
        val minute = calendar.get(Calendar.MINUTE)
        val isFriday = calendar.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        val bucket = "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.DAY_OF_YEAR)}-$hour"

        if (!forceRefresh &&
            cachedScene != null &&
            cachedHourBucket == bucket &&
            (nowMs - cachedAtMs) < AI_CACHE_TTL_MS &&
            (cachedScene?.source == TimeSceneSource.AI || !aiEnabled || apiConfig == null)
        ) {
            val formatted = LocalTimeSceneEngine.formatLocalTimeBn(hour, minute)
            return cachedScene!!.copy(formattedLocalTime = formatted)
        }

        if (!aiEnabled || apiConfig == null || apiConfig.apiKey.isBlank()) {
            val local = localEngine.buildLocalScene(
                verifiedDuas = verifiedDuas,
                calendar = calendar,
                fallbackNoteBn = if (forceRefresh) {
                    "AI সেটআপ করা নেই — লোকাল সময় ব্যবহার করা হয়েছে"
                } else {
                    null
                },
            )
            cache(local, bucket, nowMs)
            return local
        }

        val context = RecommendationContext.now(calendar = calendar)
        val aiResult = aiProvider.determineTimeScene(
            config = apiConfig,
            context = context,
            minuteOfHour = minute,
            candidates = verifiedDuas.filter { it.isEffectivelyVerified },
            userMemoryLines = userMemoryLines,
        )

        return when (aiResult) {
            is AiTimeSceneResponse.Success -> {
                val aiDuaId = aiResult.suggestions
                    .firstOrNull { it.actionType == TimeSceneActionType.OPEN_DUA && !it.duaId.isNullOrBlank() }
                    ?.duaId
                    ?: localEngine.resolveDuaForScene(verifiedDuas, aiResult.scene, isFriday)?.id
                val resolved = TimeSceneState(
                    scene = aiResult.scene,
                    source = TimeSceneSource.AI,
                    headlineBn = aiResult.headlineBn,
                    summaryBn = aiResult.summaryBn,
                    formattedLocalTime = LocalTimeSceneEngine.formatLocalTimeBn(hour, minute),
                    suggestions = aiResult.suggestions,
                    updatedAtMs = nowMs,
                    fallbackNoteBn = null,
                    recommendedDuaId = aiDuaId,
                )
                cache(resolved, bucket, nowMs)
                resolved
            }
            is AiTimeSceneResponse.Failure -> {
                val local = localEngine.buildLocalScene(
                    verifiedDuas = verifiedDuas,
                    calendar = calendar,
                    fallbackNoteBn = if (forceRefresh) {
                        "AI পাওয়া যায়নি — লোকাল সময় ব্যবহার করা হয়েছে"
                    } else {
                        null
                    },
                )
                cache(local, bucket, nowMs)
                local
            }
        }
    }

    private fun cache(state: TimeSceneState, bucket: String, nowMs: Long) {
        cachedScene = state
        cachedHourBucket = bucket
        cachedAtMs = nowMs
    }

    companion object {
        private val AI_CACHE_TTL_MS = TimeUnit.MINUTES.toMillis(20)
    }
}
