package com.example.domain.agent

import android.content.Context
import com.example.data.local.db.AgentActionLogEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.UserMemorySource
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.SleepScheduleConfig
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.WidgetConfig
import com.example.data.repository.AiChatRepository
import com.example.data.repository.AiMemoryRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.widget.WidgetUpdater
import com.example.worker.RotationScheduler

class AndroidSettingsAgentGateway(
    private val appContext: Context,
    private val prefsRepo: UserPreferencesRepository,
    private val duaRepo: DuaRepository,
    private val recommendationRepo: RecommendationRepository,
    private val memoryRepo: AiMemoryRepository,
    private val chatRepo: AiChatRepository,
) : SettingsAgentGateway {

    override suspend fun getWidgetConfig(): WidgetConfig = prefsRepo.getWidgetConfigSnapshot()
    override suspend fun getSleepSchedule(): SleepScheduleConfig = prefsRepo.getSleepScheduleSnapshot()
    override suspend fun getPinnedDuaId(): String? = prefsRepo.getManualPinnedDuaIdSnapshot()
    override suspend fun getAiSetIntervalFlag(): Boolean = prefsRepo.getAiManagedMetaSnapshot().intervalSetByAi
    override suspend fun getAiSetSleepFlag(): Boolean = prefsRepo.getAiManagedMetaSnapshot().sleepSetByAi
    override suspend fun getVerifiedDuaById(id: String): DuaEntity? = duaRepo.getVerifiedDuaById(id)

    override suspend fun setRefreshInterval(minutes: Int, setByAi: Boolean) {
        RotationScheduler.apply(appContext, minutes, prefsRepo = prefsRepo, setByAi = setByAi)
    }

    override suspend fun setSleepSchedule(schedule: SleepScheduleConfig, setByAi: Boolean) {
        prefsRepo.saveSleepSchedule(schedule, setByAi = setByAi)
    }

    override suspend fun setWidgetLanguages(
        arabic: Boolean,
        pronunciation: Boolean,
        bengali: Boolean,
        english: Boolean,
    ) {
        val current = prefsRepo.getWidgetConfigSnapshot()
        prefsRepo.saveWidgetConfig(
            current.copy(
                showArabic = arabic,
                showBengaliPronunciation = pronunciation,
                showBengaliMeaning = bengali,
                showEnglishTranslation = english,
            ),
        )
    }

    override suspend fun setBackgroundMode(mode: BackgroundUpdateMode) {
        val current = prefsRepo.getWidgetConfigSnapshot()
        prefsRepo.saveWidgetConfig(current.copy(backgroundMode = mode))
    }

    override suspend fun pinDua(dua: DuaEntity) {
        recommendationRepo.pinManualDua(dua)
    }

    override suspend fun unpinDua() {
        prefsRepo.clearManualPin()
    }

    override suspend fun setCountdownVisible(visible: Boolean) {
        prefsRepo.saveShowCountdown(visible)
    }

    override suspend fun addMemory(type: String, text: String): String? =
        memoryRepo.addMemory(type = type, text = text, source = UserMemorySource.CHAT)?.id

    override suspend fun removeMemoryById(id: String) {
        memoryRepo.removeById(id)
    }

    override suspend fun removeMemoryByText(type: String?, text: String): String? {
        memoryRepo.removeByText(text, type)
        return null
    }

    override suspend fun logAction(
        actionType: String,
        summaryBn: String,
        payloadJson: String,
        undoJson: String,
    ): Long = chatRepo.logAgentAction(actionType, summaryBn, payloadJson, undoJson)

    override suspend fun getActionLog(logId: Long): AgentActionLogEntity? =
        chatRepo.getActionLogById(logId)

    override suspend fun markActionUndone(logId: Long) {
        chatRepo.markActionUndone(logId)
    }

    override suspend fun onWidgetStateChanged() {
        WidgetUpdater.updateAllWidgets(appContext, force = true)
    }
}
