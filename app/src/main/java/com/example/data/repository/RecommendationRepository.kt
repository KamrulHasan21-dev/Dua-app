package com.example.data.repository

import com.example.data.local.db.DuaEntity
import com.example.data.local.db.RecommendationSource
import com.example.data.local.db.UsageEventType
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.WidgetConfig
import com.example.data.local.prefs.WidgetLanguageMode
import com.example.data.remote.AIProvider
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiConnectionTestResult
import com.example.data.remote.AiSelectionResponse
import com.example.data.remote.AiTranslationResponse
import com.example.data.remote.TranslationTargetLanguage
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.RecommendationContext
import com.example.domain.model.RecommendationResult
import com.example.domain.recommendation.BedtimeProtectionEngine
import com.example.domain.recommendation.BedtimeStatus
import com.example.domain.recommendation.RecommendationEngine
import java.util.Calendar
import java.util.concurrent.TimeUnit

class RecommendationRepository(
    private val duaRepository: DuaRepository,
    private val backgroundRepository: BackgroundRepository,
    private val prefsRepo: UserPreferencesRepository,
    private val localEngine: RecommendationEngine,
    private val aiProvider: AIProvider,
    private val bedtimeEngine: BedtimeProtectionEngine = BedtimeProtectionEngine(),
) {
    /**
     * Resolves the active Dua for display on Home and Widget.
     * - `forceRefresh = true`: user explicitly requested a new recommendation.
     * - `evaluateTransition = true`: app-open or background adaptive evaluation where the AI/local engine
     *   decides WHETHER changing improves relevance (and retains current Dua when still optimal).
     */
    suspend fun getOrComputeCurrentDua(
        forceRefresh: Boolean = false,
        allowAiCall: Boolean = false,
        evaluateTransition: Boolean = false,
        calendar: Calendar = Calendar.getInstance(),
    ): RecommendationResult? {
        duaRepository.ensureSeededIfFirstLaunch()
        backgroundRepository.ensureSeededIfFirstLaunch()

        val verifiedDuas = duaRepository.getVerifiedDuas()
        if (verifiedDuas.isEmpty()) return null

        val widgetConfig = prefsRepo.getWidgetConfigSnapshot()
        val personalCtx = prefsRepo.getPersonalContextSnapshot()
        val behavior = prefsRepo.getAppBehaviorSnapshot()
        val aiSettings = prefsRepo.getAiSettingsSnapshot()
        val recentFeedback = duaRepository.getRecentFeedback(50)

        val context = RecommendationContext.now(
            routineNote = personalCtx.routineNote,
            focusKeywords = personalCtx.focusKeywords,
            preferredSleepHour = personalCtx.preferredSleepHour,
            preferredWakeHour = personalCtx.preferredWakeHour,
            calendar = calendar,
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

        // 2. Adaptive Bedtime Protection (learned from routine & feedback or user-configured window)
        val bedtimeStatus = bedtimeEngine.evaluate(
            behavior = behavior,
            personalContext = personalCtx,
            verifiedDuas = verifiedDuas,
            recentFeedback = recentFeedback,
            calendar = calendar,
        )
        val currentActiveId = prefsRepo.getActiveDuaIdSnapshot()
        if (bedtimeStatus.isProtectionActive && bedtimeStatus.sleepingDua != null) {
            val sleepDua = bedtimeStatus.sleepingDua
            val reason = "রাতের বিশ্রাম সুরক্ষা সক্রিয় — যাচাইকৃত ঘুমের দোয়া সংরক্ষিত"
            if (currentActiveId != sleepDua.id) {
                prefsRepo.setActiveDua(sleepDua.id, reason, RecommendationSource.BEDTIME)
                duaRepository.recordRecommendation(
                    duaId = sleepDua.id,
                    timeSlot = context.timeSlot.key,
                    source = RecommendationSource.BEDTIME,
                    reason = reason,
                )
                backgroundRepository.selectAndApplyBackgroundForDua(
                    dua = sleepDua,
                    timeSlot = context.timeSlot,
                    forceChange = false,
                )
            }
            return RecommendationResult(
                dua = sleepDua,
                source = RecommendationSource.BEDTIME,
                reason = reason,
                timeSlot = context.timeSlot,
            )
        }

        // 3. Return current active dua as-is only when neither refreshing nor adaptively re-evaluating
        if (!forceRefresh && !evaluateTransition && currentActiveId != null) {
            val existing = duaRepository.getVerifiedDuaById(currentActiveId)
            if (existing != null) {
                return RecommendationResult(
                    dua = existing,
                    source = RecommendationSource.LOCAL,
                    reason = prefsRepo.getActiveReasonSnapshot().ifBlank { "${context.timeSlot.labelBn}ের নির্বাচিত দোয়া" },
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
        val recentUsage = duaRepository.getRecentUsageEvents(40)

        // 4. Optional AI call when enabled, configured, allowed, and cooldown + signature checks pass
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
                !forceRefresh

            if (isDuplicateContext && evaluateTransition && currentActiveId != null) {
                val activeExisting = duaRepository.getVerifiedDuaById(currentActiveId)
                if (activeExisting != null) {
                    return RecommendationResult(
                        dua = activeExisting,
                        source = RecommendationSource.AI,
                        reason = "একই প্রসঙ্গে বর্তমান দোয়াটি প্রাসঙ্গিক",
                        timeSlot = context.timeSlot,
                    )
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
                        currentDuaId = currentActiveId,
                    )

                    if (aiResponse is AiSelectionResponse.Selected) {
                        val targetId = if (aiResponse.shouldKeepCurrent && !forceRefresh && currentActiveId != null) {
                            currentActiveId
                        } else {
                            aiResponse.duaId
                        }
                        val sameOnForcedRefresh = forceRefresh && targetId == currentActiveId && verifiedDuas.size > 1
                        val verifiedDua = if (!sameOnForcedRefresh) duaRepository.getVerifiedDuaById(targetId) else null
                        if (verifiedDua != null) {
                            val switched = verifiedDua.id != currentActiveId
                            prefsRepo.recordAiSelection(verifiedDua.id, signature, now)
                            if (switched) {
                                prefsRepo.setActiveDua(verifiedDua.id, aiResponse.reason, RecommendationSource.AI)
                                duaRepository.recordRecommendation(
                                    duaId = verifiedDua.id,
                                    timeSlot = context.timeSlot.key,
                                    source = RecommendationSource.AI,
                                    reason = aiResponse.reason,
                                )
                                backgroundRepository.selectAndApplyBackgroundForDua(
                                    dua = verifiedDua,
                                    timeSlot = context.timeSlot,
                                    forceChange = true,
                                )
                            }
                            val translated = ensurePreferredLanguageTranslation(verifiedDua, widgetConfig).first
                            return RecommendationResult(
                                dua = translated,
                                source = RecommendationSource.AI,
                                reason = aiResponse.reason,
                                timeSlot = context.timeSlot,
                            )
                        }
                    }
                }
            }
        }

        // 5. Local deterministic adaptive decision (retains relevant dua when switching adds no relevance)
        val decision = localEngine.evaluateAdaptiveDecision(
            verifiedDuas = verifiedDuas,
            context = context,
            preferences = preferences,
            recentHistory = recentHistory,
            recentFeedback = recentFeedback,
            backgroundMode = widgetConfig.backgroundMode,
            manualCategory = widgetConfig.manualCategory,
            personalizationEnabled = aiSettings.personalizationEnabled,
            currentActiveDuaId = currentActiveId,
            userInitiatedRefresh = forceRefresh,
            recentUsageEvents = recentUsage,
        ) ?: return null

        val result = decision.selectedResult
        if (decision.shouldChange || currentActiveId == null) {
            prefsRepo.setActiveDua(result.dua.id, result.reason, result.source)
            duaRepository.recordRecommendation(
                duaId = result.dua.id,
                timeSlot = context.timeSlot.key,
                source = result.source,
                reason = result.reason,
            )
            backgroundRepository.selectAndApplyBackgroundForDua(
                dua = result.dua,
                timeSlot = context.timeSlot,
                forceChange = forceRefresh || currentActiveId != result.dua.id,
            )
        }
        val translatedDua = if (allowAiCall) {
            ensurePreferredLanguageTranslation(result.dua, widgetConfig).first
        } else {
            result.dua
        }
        return result.copy(dua = translatedDua)
    }

    suspend fun ensurePreferredLanguageTranslation(
        dua: DuaEntity,
        widgetConfig: WidgetConfig,
    ): Pair<DuaEntity, String?> = ensurePreferredLanguageTranslation(
        dua = dua,
        needBengali = widgetConfig.effectiveShowBengaliMeaning(),
        needEnglish = widgetConfig.effectiveShowEnglish(),
    )

    suspend fun ensurePreferredLanguageTranslation(
        dua: DuaEntity,
        languageMode: WidgetLanguageMode,
    ): Pair<DuaEntity, String?> = ensurePreferredLanguageTranslation(
        dua = dua,
        needBengali = languageMode.includesBengali(),
        needEnglish = languageMode.includesEnglish(),
    )

    /**
     * Generates and caches clearly labeled AI translations when the user's preferred language
     * translation is missing and an AI provider is enabled + configured.
     */
    suspend fun ensurePreferredLanguageTranslation(
        dua: DuaEntity,
        needBengali: Boolean,
        needEnglish: Boolean,
    ): Pair<DuaEntity, String?> {
        var working = dua
        val needsBn = needBengali && working.effectiveBengaliMeaning().first.isBlank()
        val needsEn = needEnglish && working.effectiveEnglishTranslation().first.isBlank()
        if (!needsBn && !needsEn) return working to null

        val aiSettings = prefsRepo.getAiSettingsSnapshot()
        if (!aiSettings.aiEnabled || !aiSettings.isConfigured) {
            return working to null
        }
        val decryptedKey = prefsRepo.decryptApiKey(aiSettings)
        if (decryptedKey.isBlank()) return working to null

        val apiConfig = AiApiConfig(
            protocol = aiSettings.protocol,
            baseUrl = aiSettings.baseUrl,
            apiKey = decryptedKey,
            modelName = aiSettings.modelName,
        )
        var lastNotice: String? = null
        if (needsBn) {
            when (val res = aiProvider.translateDua(apiConfig, working, TranslationTargetLanguage.BENGALI)) {
                is AiTranslationResponse.Success -> {
                    working = duaRepository.saveAiTranslation(
                        duaId = working.id,
                        targetLanguage = TranslationTargetLanguage.BENGALI,
                        translatedText = res.translatedText,
                        modelName = res.modelName,
                    ) ?: working
                    lastNotice = "বাংলা অনুবাদ AI দ্বারা তৈরি হয়েছে"
                }
                is AiTranslationResponse.Failure -> lastNotice = res.userSafeMessage
            }
        }
        if (needsEn) {
            when (val res = aiProvider.translateDua(apiConfig, working, TranslationTargetLanguage.ENGLISH)) {
                is AiTranslationResponse.Success -> {
                    working = duaRepository.saveAiTranslation(
                        duaId = working.id,
                        targetLanguage = TranslationTargetLanguage.ENGLISH,
                        translatedText = res.translatedText,
                        modelName = res.modelName,
                    ) ?: working
                    lastNotice = "ইংরেজি অনুবাদ AI দ্বারা তৈরি হয়েছে"
                }
                is AiTranslationResponse.Failure -> lastNotice = res.userSafeMessage
            }
        }
        return working to lastNotice
    }

    suspend fun translateDuaOnDemand(
        dua: DuaEntity,
        targetLanguage: TranslationTargetLanguage,
    ): Pair<DuaEntity, String> {
        val aiSettings = prefsRepo.getAiSettingsSnapshot()
        if (!aiSettings.isConfigured) {
            return dua to "AI অনুবাদের জন্য সেটিংস থেকে AI API কনফিগার করুন।"
        }
        val decryptedKey = prefsRepo.decryptApiKey(aiSettings)
        if (decryptedKey.isBlank()) {
            return dua to "সঠিক AI API Key পাওয়া যায়নি।"
        }
        return when (
            val res = aiProvider.translateDua(
                config = AiApiConfig(
                    protocol = aiSettings.protocol,
                    baseUrl = aiSettings.baseUrl,
                    apiKey = decryptedKey,
                    modelName = aiSettings.modelName,
                ),
                dua = dua,
                targetLanguage = targetLanguage,
            )
        ) {
            is AiTranslationResponse.Success -> {
                val saved = duaRepository.saveAiTranslation(
                    duaId = dua.id,
                    targetLanguage = targetLanguage,
                    translatedText = res.translatedText,
                    modelName = res.modelName,
                ) ?: dua
                saved to "AI অনুবাদ সংরক্ষিত হয়েছে (স্পষ্টভাবে AI-উৎপন্ন হিসেবে চিহ্নিত)"
            }
            is AiTranslationResponse.Failure -> dua to res.userSafeMessage
        }
    }

    /**
     * Triggered once per genuine background-to-foreground transition when
     * "Change Dua When App Opens" is enabled. Lets the adaptive engine decide
     * whether a new Dua and background should be selected without forced arbitrary swaps.
     */
    suspend fun handleAppOpenRefresh(
        calendar: Calendar = Calendar.getInstance(),
    ): RecommendationResult? {
        val widgetConfig = prefsRepo.getWidgetConfigSnapshot()
        if (widgetConfig.backgroundMode == BackgroundUpdateMode.MANUAL ||
            prefsRepo.getManualPinnedDuaIdSnapshot() != null
        ) {
            return getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false, calendar = calendar)
        }
        val forceIfRandom = widgetConfig.backgroundMode == BackgroundUpdateMode.RANDOM
        return getOrComputeCurrentDua(
            forceRefresh = forceIfRandom,
            allowAiCall = true,
            evaluateTransition = true,
            calendar = calendar,
        )
    }

    /**
     * Triggered when the device is unlocked (ACTION_USER_PRESENT) and unlock refresh is enabled.
     * Respects manual override/pin and Bedtime Protection; otherwise always selects a NEW verified Dua
     * (never retaining the previous Dua when alternatives exist).
     */
    suspend fun handleDeviceUnlockRefresh(
        calendar: Calendar = Calendar.getInstance(),
    ): RecommendationResult? {
        duaRepository.ensureSeededIfFirstLaunch()
        backgroundRepository.ensureSeededIfFirstLaunch()

        val verifiedDuas = duaRepository.getVerifiedDuas()
        if (verifiedDuas.isEmpty()) return null

        val widgetConfig = prefsRepo.getWidgetConfigSnapshot()
        val personalCtx = prefsRepo.getPersonalContextSnapshot()
        val behavior = prefsRepo.getAppBehaviorSnapshot()
        val aiSettings = prefsRepo.getAiSettingsSnapshot()
        val recentFeedback = duaRepository.getRecentFeedback(50)

        val context = RecommendationContext.now(
            routineNote = personalCtx.routineNote,
            focusKeywords = personalCtx.focusKeywords,
            preferredSleepHour = personalCtx.preferredSleepHour,
            preferredWakeHour = personalCtx.preferredWakeHour,
            calendar = calendar,
        )

        // 1. Manual pin or manual mode must remain respected on unlock
        val manualPinnedId = prefsRepo.getManualPinnedDuaIdSnapshot()
        if (widgetConfig.backgroundMode == BackgroundUpdateMode.MANUAL || manualPinnedId != null) {
            val targetId = manualPinnedId ?: prefsRepo.getActiveDuaIdSnapshot()
            val manualDua = targetId?.let { duaRepository.getVerifiedDuaById(it) }
            if (manualDua != null) {
                val translated = ensurePreferredLanguageTranslation(manualDua, widgetConfig).first
                return RecommendationResult(
                    dua = translated,
                    source = RecommendationSource.MANUAL,
                    reason = "ম্যানুয়াল নির্বাচন (ব্যবহারকারীর অগ্রাধিকার)",
                    timeSlot = context.timeSlot,
                )
            }
        }

        // 2. Bedtime Protection must remain respected on unlock
        val bedtimeStatus = bedtimeEngine.evaluate(
            behavior = behavior,
            personalContext = personalCtx,
            verifiedDuas = verifiedDuas,
            recentFeedback = recentFeedback,
            calendar = calendar,
        )
        val currentActiveId = prefsRepo.getActiveDuaIdSnapshot()
        if (bedtimeStatus.isProtectionActive && bedtimeStatus.sleepingDua != null) {
            val sleepDua = bedtimeStatus.sleepingDua
            val reason = "রাতের বিশ্রাম সুরক্ষা সক্রিয় — যাচাইকৃত ঘুমের দোয়া সংরক্ষিত"
            if (currentActiveId != sleepDua.id) {
                prefsRepo.setActiveDua(sleepDua.id, reason, RecommendationSource.BEDTIME)
                duaRepository.recordRecommendation(
                    duaId = sleepDua.id,
                    timeSlot = context.timeSlot.key,
                    source = RecommendationSource.BEDTIME,
                    reason = reason,
                )
                backgroundRepository.selectAndApplyBackgroundForDua(
                    dua = sleepDua,
                    timeSlot = context.timeSlot,
                    forceChange = false,
                )
            }
            val translated = ensurePreferredLanguageTranslation(sleepDua, widgetConfig).first
            return RecommendationResult(
                dua = translated,
                source = RecommendationSource.BEDTIME,
                reason = reason,
                timeSlot = context.timeSlot,
            )
        }

        // 3. Normal unlock refresh: select a NEW verified Dua (do not retain previous Dua)
        val freshPool = if (currentActiveId != null && verifiedDuas.size > 1) {
            verifiedDuas.filter { it.id != currentActiveId }
        } else {
            verifiedDuas
        }
        val preferences = duaRepository.getPreferenceProfiles()
        val recentHistory = duaRepository.getRecentHistory(20)
        val recentUsage = duaRepository.getRecentUsageEvents(40)

        if (widgetConfig.backgroundMode == BackgroundUpdateMode.AI_RECOMMENDED &&
            aiSettings.aiEnabled &&
            aiSettings.isConfigured
        ) {
            val now = System.currentTimeMillis()
            val cooldownPassed = (now - aiSettings.lastAiCallTimestamp) >= AI_COOLDOWN_MS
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
                        candidates = freshPool,
                        topPreferredCategory = topCategory,
                        currentDuaId = null,
                    )
                    if (aiResponse is AiSelectionResponse.Selected) {
                        val picked = duaRepository.getVerifiedDuaById(aiResponse.duaId)
                        if (picked != null && (picked.id != currentActiveId || verifiedDuas.size == 1)) {
                            prefsRepo.recordAiSelection(picked.id, context.signature(), now)
                            prefsRepo.setActiveDua(picked.id, aiResponse.reason, RecommendationSource.AI)
                            duaRepository.recordRecommendation(
                                duaId = picked.id,
                                timeSlot = context.timeSlot.key,
                                source = RecommendationSource.AI,
                                reason = aiResponse.reason,
                            )
                            backgroundRepository.selectAndApplyBackgroundForDua(
                                dua = picked,
                                timeSlot = context.timeSlot,
                                forceChange = true,
                            )
                            val translated = ensurePreferredLanguageTranslation(picked, widgetConfig).first
                            return RecommendationResult(
                                dua = translated,
                                source = RecommendationSource.AI,
                                reason = aiResponse.reason,
                                timeSlot = context.timeSlot,
                            )
                        }
                    }
                }
            }
        }

        val decision = localEngine.evaluateAdaptiveDecision(
            verifiedDuas = verifiedDuas,
            context = context,
            preferences = preferences,
            recentHistory = recentHistory,
            recentFeedback = recentFeedback,
            backgroundMode = widgetConfig.backgroundMode,
            manualCategory = widgetConfig.manualCategory,
            personalizationEnabled = aiSettings.personalizationEnabled,
            currentActiveDuaId = currentActiveId,
            userInitiatedRefresh = true,
            recentUsageEvents = recentUsage,
        ) ?: return null

        val result = decision.selectedResult
        prefsRepo.setActiveDua(result.dua.id, result.reason, result.source)
        duaRepository.recordRecommendation(
            duaId = result.dua.id,
            timeSlot = context.timeSlot.key,
            source = result.source,
            reason = result.reason,
        )
        backgroundRepository.selectAndApplyBackgroundForDua(
            dua = result.dua,
            timeSlot = context.timeSlot,
            forceChange = true,
        )
        val translatedDua = ensurePreferredLanguageTranslation(result.dua, widgetConfig).first
        return result.copy(dua = translatedDua)
    }

    /**
     * Triggered by WorkManager periodic/adaptive evaluation: never forces a swap if current Dua stays relevant.
     */
    suspend fun evaluateAdaptiveBackgroundUpdate(
        calendar: Calendar = Calendar.getInstance(),
    ): RecommendationResult? {
        val widgetConfig = prefsRepo.getWidgetConfigSnapshot()
        val forceIfRandom = widgetConfig.backgroundMode == BackgroundUpdateMode.RANDOM
        return getOrComputeCurrentDua(
            forceRefresh = forceIfRandom,
            allowAiCall = true,
            evaluateTransition = true,
            calendar = calendar,
        )
    }

    suspend fun evaluateCurrentBedtimeStatus(
        calendar: Calendar = Calendar.getInstance(),
    ): BedtimeStatus {
        duaRepository.ensureSeededIfFirstLaunch()
        return bedtimeEngine.evaluate(
            behavior = prefsRepo.getAppBehaviorSnapshot(),
            personalContext = prefsRepo.getPersonalContextSnapshot(),
            verifiedDuas = duaRepository.getVerifiedDuas(),
            recentFeedback = duaRepository.getRecentFeedback(50),
            calendar = calendar,
        )
    }

    suspend fun pinManualDua(dua: DuaEntity) {
        if (!dua.isEffectivelyVerified) return
        val slot = ContextTimeSlot.current()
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
        duaRepository.logUsageEvent(
            eventType = UsageEventType.PIN_WIDGET_DUA,
            duaId = dua.id,
            category = dua.category,
            timeSlot = slot.key,
        )
        backgroundRepository.selectAndApplyBackgroundForDua(dua = dua, timeSlot = slot, forceChange = false)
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
