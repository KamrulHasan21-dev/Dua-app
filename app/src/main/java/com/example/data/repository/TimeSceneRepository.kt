package com.example.data.repository

import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiTimeSceneResponse
import com.example.domain.model.RecommendationContext
import com.example.domain.model.TimeSceneSource
import com.example.domain.model.TimeSceneState
import com.example.domain.recommendation.LocalTimeSceneEngine
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Coordinates AI-powered time-of-day scene classification and contextual suggestions,
 * with automatic fallback to [LocalTimeSceneEngine] whenever AI is disabled, unconfigured,
 * offline, or returns an invalid response.
 */
class TimeSceneRepository(
    private val duaRepository: DuaRepository? = null,
    private val prefsRepo: UserPreferencesRepository? = null,
    private val aiProvider: AIProvider,
    private val localEngine: LocalTimeSceneEngine = LocalTimeSceneEngine(),
    private val memoryRepository: AiMemoryRepository? = null,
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
                val resolved = TimeSceneState(
                    scene = aiResult.scene,
                    source = TimeSceneSource.AI,
                    headlineBn = aiResult.headlineBn,
                    summaryBn = aiResult.summaryBn,
                    formattedLocalTime = LocalTimeSceneEngine.formatLocalTimeBn(hour, minute),
                    suggestions = aiResult.suggestions,
                    updatedAtMs = nowMs,
                    fallbackNoteBn = null,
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
