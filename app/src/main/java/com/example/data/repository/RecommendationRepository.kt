package com.example.data.repository

import com.example.data.local.db.DuaEntity
import com.example.data.local.db.RecommendationSource
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiConnectionTestResult
import com.example.data.remote.AiSelectionResponse
import com.example.domain.model.RecommendationContext
import com.example.domain.model.RecommendationResult
import com.example.domain.recommendation.RecommendationEngine
import java.util.concurrent.TimeUnit

class RecommendationRepository(
    private val duaRepository: DuaRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val localEngine: RecommendationEngine,
    private val aiProvider: AIProvider,
) {
    /**
     * Resolves the active Dua for display on Home and Widget.
     * Prioritizes manual pin -> cached active dua -> local deterministic engine -> optional AI (when requested/eligible).
     */
    suspend fun getOrComputeCurrentDua(
        forceRefresh: Boolean = false,
        allowAiCall: Boolean = false,
    ): RecommendationResult? {
        duaRepository.ensureSeededIfFirstLaunch()
        val verifiedDuas = duaRepository.getVerifiedDuas()
        if (verifiedDuas.isEmpty()) return null

        val widgetConfig = prefsRepo.getWidgetConfigSnapshot()
        val personalCtx = prefsRepo.getPersonalContextSnapshot()
        val aiSettings = prefsRepo.getAiSettingsSnapshot()
        val context = RecommendationContext.now(
            routineNote = personalCtx.routineNote,
            focusKeywords = personalCtx.focusKeywords,
            preferredSleepHour = personalCtx.preferredSleepHour,
            preferredWakeHour = personalCtx.preferredWakeHour,
        )

        // 1. Respect manual pin / manual mode unless explicitly refreshing
        val manualPinnedId = prefsRepo.getManualPinnedDuaIdSnapshot()
        if (!forceRefresh && (widgetConfig.backgroundMode == BackgroundUpdateMode.MANUAL || manualPinnedId != null)) {
            val targetId = manualPinnedId ?: prefsRepo.getActiveDuaIdSnapshot()
            val manualDua = targetId?.let { duaRepository.getVerifiedDuaById(it) }
            if (manualDua != null) {
                return RecommendationResult(
                    dua = manualDua,
                    source = RecommendationSource.MANUAL,
                    reason = "ম্যানুয়াল নির্বাচন (ব্যবহারকারীর অগ্রাধিকার)",
                    timeSlot = context.timeSlot,
                )
            }
        }

        // 2. If not forcing refresh and an active verified dua exists, return it without burning tokens
        val currentActiveId = prefsRepo.getActiveDuaIdSnapshot()
        if (!forceRefresh && currentActiveId != null) {
            val existing = duaRepository.getVerifiedDuaById(currentActiveId)
            if (existing != null) {
                return RecommendationResult(
                    dua = existing,
                    source = RecommendationSource.LOCAL,
                    reason = "${context.timeSlot.labelBn}ের নির্বাচিত দোয়া",
                    timeSlot = context.timeSlot,
                )
            }
        }

        // Clear manual pin when user explicitly refreshes
        if (forceRefresh && manualPinnedId != null) {
            prefsRepo.clearManualPin()
        }

        val preferences = duaRepository.getPreferenceProfiles()
        val recentHistory = duaRepository.getRecentHistory(20)
        val recentFeedback = duaRepository.getRecentFeedback(50)

        // 3. Optional AI call ONLY when enabled, configured, allowed, and cooldown + dedup pass
        if (allowAiCall &&
            widgetConfig.backgroundMode == BackgroundUpdateMode.AI_RECOMMENDED &&
            aiSettings.aiEnabled &&
            aiSettings.isConfigured
        ) {
            val now = System.currentTimeMillis()
            val cooldownPassed = (now - aiSettings.lastAiCallTimestamp) >= AI_COOLDOWN_MS
            val signature = context.signature()
            val isDuplicateContext = signature == aiSettings.lastAiContextSignature &&
                aiSettings.lastAiDuaId != null &&
                aiSettings.lastAiDuaId != currentActiveId &&
                !forceRefresh

            if (isDuplicateContext) {
                val cachedDua = duaRepository.getVerifiedDuaById(aiSettings.lastAiDuaId!!)
                if (cachedDua != null) {
                    prefsRepo.setActiveDua(cachedDua.id, "ক্যাশড AI সুপারিশ", RecommendationSource.AI)
                    return RecommendationResult(cachedDua, RecommendationSource.AI, "ক্যাশড AI সুপারিশ", context.timeSlot)
                }
            }

            if (cooldownPassed) {
                val decryptedKey = prefsRepo.decryptApiKey(aiSettings)
                if (decryptedKey.isNotBlank()) {
                    val topCategory = if (aiSettings.personalizationEnabled) {
                        preferences.maxByOrNull { it.score }?.category
                    } else null

                    val aiResponse = aiProvider.selectVerifiedDuaId(
                        config = AiApiConfig(
                            protocol = aiSettings.protocol,
                            baseUrl = aiSettings.baseUrl,
                            apiKey = decryptedKey,
                            modelName = aiSettings.modelName,
                        ),
                        context = context,
                        candidates = verifiedDuas,
                        topPreferredCategory = topCategory,
                    )

                    if (aiResponse is AiSelectionResponse.Selected) {
                        val verifiedDua = duaRepository.getVerifiedDuaById(aiResponse.duaId)
                        if (verifiedDua != null) {
                            prefsRepo.recordAiSelection(verifiedDua.id, signature, now)
                            prefsRepo.setActiveDua(verifiedDua.id, aiResponse.reason, RecommendationSource.AI)
                            duaRepository.recordRecommendation(
                                duaId = verifiedDua.id,
                                timeSlot = context.timeSlot.key,
                                source = RecommendationSource.AI,
                                reason = aiResponse.reason,
                            )
                            return RecommendationResult(
                                dua = verifiedDua,
                                source = RecommendationSource.AI,
                                reason = aiResponse.reason,
                                timeSlot = context.timeSlot,
                            )
                        }
                    }
                }
            }
        }

        // 4. Local deterministic adaptive recommendation (always works offline at zero token cost)
        val localResult = localEngine.recommend(
            verifiedDuas = verifiedDuas,
            context = context,
            preferences = preferences,
            recentHistory = recentHistory,
            recentFeedback = recentFeedback,
            backgroundMode = widgetConfig.backgroundMode,
            manualCategory = widgetConfig.manualCategory,
            personalizationEnabled = aiSettings.personalizationEnabled,
            excludeDuaId = if (forceRefresh) currentActiveId else null,
        ) ?: return null

        prefsRepo.setActiveDua(localResult.dua.id, localResult.reason, localResult.source)
        duaRepository.recordRecommendation(
            duaId = localResult.dua.id,
            timeSlot = context.timeSlot.key,
            source = localResult.source,
            reason = localResult.reason,
        )
        return localResult
    }

    suspend fun pinManualDua(dua: DuaEntity) {
        val slot = com.example.domain.model.ContextTimeSlot.current()
        val reason = "ম্যানুয়াল পিন: ${dua.titleBn}"
        prefsRepo.setActiveDua(
            duaId = dua.id,
            reason = reason,
            source = RecommendationSource.MANUAL,
            manualPin = true,
        )
        duaRepository.recordRecommendation(
            duaId = dua.id,
            timeSlot = slot.key,
            source = RecommendationSource.MANUAL,
            reason = reason,
        )
    }

    suspend fun testAiConnection(
        protocol: String,
        baseUrl: String,
        rawApiKey: String,
        modelName: String,
    ): AiConnectionTestResult {
        val effectiveKey = rawApiKey.ifBlank {
            val saved = prefsRepo.getAiSettingsSnapshot()
            prefsRepo.decryptApiKey(saved)
        }
        return aiProvider.testConnection(
            AiApiConfig(
                protocol = protocol,
                baseUrl = baseUrl,
                apiKey = effectiveKey,
                modelName = modelName,
            ),
        )
    }

    companion object {
        private val AI_COOLDOWN_MS = TimeUnit.MINUTES.toMillis(15)
    }
}
