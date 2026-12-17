package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.prefs.AiApiSettings
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.PersonalContextConfig
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AiConnectionTestResult
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.ui.theme.AppThemeMode
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val aiProtocol: String = "OpenAI-Compatible",
    val baseUrl: String = "",
    val modelName: String = "",
    val apiKeyInput: String = "",
    val hasStoredApiKey: Boolean = false,
    val aiEnabled: Boolean = false,
    val personalizationEnabled: Boolean = true,
    val isEditingApi: Boolean = true,
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestSuccess: Boolean? = null,
    val routineNote: String = "",
    val focusKeywords: String = "",
    val preferredSleepHour: Int = 22,
    val preferredWakeHour: Int = 5,
    val backgroundMode: BackgroundUpdateMode = BackgroundUpdateMode.AI_RECOMMENDED,
    val learnedProfiles: List<PreferenceProfileEntity> = emptyList(),
    val statusMessage: String? = null,
)

class SettingsViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val recommendationRepository: RecommendationRepository,
    private val prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                prefsRepository.themeMode,
                prefsRepository.aiSettings,
                prefsRepository.personalContext,
                prefsRepository.widgetConfig,
                duaRepository.preferenceProfiles,
            ) { theme, ai, ctx, widgetCfg, profiles ->
                SettingsSnapshot(theme, ai, ctx, widgetCfg.backgroundMode, profiles)
            }.collect { snap ->
                _uiState.update { state ->
                    val firstInit = state.baseUrl.isEmpty() && state.modelName.isEmpty() && !state.hasStoredApiKey
                    state.copy(
                        themeMode = snap.themeMode,
                        aiProtocol = if (firstInit) snap.ai.protocol else state.aiProtocol,
                        baseUrl = if (firstInit) snap.ai.baseUrl else state.baseUrl,
                        modelName = if (firstInit) snap.ai.modelName else state.modelName,
                        hasStoredApiKey = snap.ai.encryptedApiKey.isNotBlank(),
                        aiEnabled = snap.ai.aiEnabled,
                        personalizationEnabled = snap.ai.personalizationEnabled,
                        isEditingApi = if (firstInit) !snap.ai.isConfigured else state.isEditingApi,
                        routineNote = if (state.routineNote.isEmpty() && snap.ctx.routineNote.isNotEmpty()) snap.ctx.routineNote else state.routineNote,
                        focusKeywords = if (state.focusKeywords.isEmpty() && snap.ctx.focusKeywords.isNotEmpty()) snap.ctx.focusKeywords else state.focusKeywords,
                        preferredSleepHour = snap.ctx.preferredSleepHour,
                        preferredWakeHour = snap.ctx.preferredWakeHour,
                        backgroundMode = snap.bgMode,
                        learnedProfiles = snap.profiles,
                    )
                }
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            prefsRepository.saveThemeMode(mode)
        }
    }

    fun updateApiFields(
        baseUrl: String = _uiState.value.baseUrl,
        modelName: String = _uiState.value.modelName,
        apiKeyInput: String = _uiState.value.apiKeyInput,
        protocol: String = _uiState.value.aiProtocol,
    ) {
        _uiState.update {
            it.copy(
                aiProtocol = protocol,
                baseUrl = baseUrl,
                modelName = modelName,
                apiKeyInput = apiKeyInput,
                connectionTestMessage = null,
            )
        }
    }

    fun startEditingApi() {
        _uiState.update { it.copy(isEditingApi = true) }
    }

    fun saveApiConfiguration() {
        val state = _uiState.value
        if (state.baseUrl.isBlank() || state.modelName.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Base URL এবং Model Name পূরণ করুন") }
            return
        }
        if (!state.hasStoredApiKey && state.apiKeyInput.isBlank()) {
            _uiState.update { it.copy(statusMessage = "API Key দিন") }
            return
        }
        viewModelScope.launch {
            prefsRepository.saveAiApiConfig(
                protocol = state.aiProtocol,
                baseUrl = state.baseUrl,
                modelName = state.modelName,
                rawApiKey = state.apiKeyInput.ifBlank { null },
                aiEnabled = state.aiEnabled,
            )
            _uiState.update {
                it.copy(
                    apiKeyInput = "",
                    hasStoredApiKey = true,
                    isEditingApi = false,
                    statusMessage = "API কনফিগারেশন Keystore এনক্রিপশনসহ সংরক্ষিত হয়েছে",
                )
            }
        }
    }

    fun testApiConnection() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionTestMessage = null) }
            val result = recommendationRepository.testAiConnection(
                protocol = state.aiProtocol,
                baseUrl = state.baseUrl,
                rawApiKey = state.apiKeyInput,
                modelName = state.modelName,
            )
            when (result) {
                is AiConnectionTestResult.Success -> _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestSuccess = true,
                        connectionTestMessage = result.message,
                    )
                }
                is AiConnectionTestResult.Failure -> _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestSuccess = false,
                        connectionTestMessage = result.userSafeMessage,
                    )
                }
            }
        }
    }

    fun deleteApiConfiguration() {
        viewModelScope.launch {
            prefsRepository.deleteAiApiConfig()
            _uiState.update {
                it.copy(
                    baseUrl = "",
                    modelName = "",
                    apiKeyInput = "",
                    hasStoredApiKey = false,
                    aiEnabled = false,
                    isEditingApi = true,
                    connectionTestMessage = null,
                    statusMessage = "API কনফিগারেশন মুছে ফেলা হয়েছে — লোকাল ইঞ্জিন সচল থাকবে",
                )
            }
        }
    }

    fun toggleAiEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setAiEnabled(enabled)
            _uiState.update { it.copy(aiEnabled = enabled) }
        }
    }

    fun togglePersonalization(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.setPersonalizationEnabled(enabled)
            _uiState.update { it.copy(personalizationEnabled = enabled) }
        }
    }

    fun updatePersonalContextFields(
        routineNote: String = _uiState.value.routineNote,
        focusKeywords: String = _uiState.value.focusKeywords,
        sleepHour: Int = _uiState.value.preferredSleepHour,
        wakeHour: Int = _uiState.value.preferredWakeHour,
    ) {
        _uiState.update {
            it.copy(
                routineNote = routineNote,
                focusKeywords = focusKeywords,
                preferredSleepHour = sleepHour.coerceIn(0, 23),
                preferredWakeHour = wakeHour.coerceIn(0, 23),
            )
        }
    }

    fun savePersonalContext() {
        val s = _uiState.value
        viewModelScope.launch {
            prefsRepository.savePersonalContext(
                PersonalContextConfig(
                    routineNote = s.routineNote,
                    preferredSleepHour = s.preferredSleepHour,
                    preferredWakeHour = s.preferredWakeHour,
                    focusKeywords = s.focusKeywords,
                ),
            )
            recommendationRepository.getOrComputeCurrentDua(forceRefresh = true, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(statusMessage = "ব্যক্তিগত রুটিন ও প্রসঙ্গ সংরক্ষিত হয়েছে") }
        }
    }

    fun clearPersonalContext() {
        viewModelScope.launch {
            prefsRepository.clearPersonalContext()
            _uiState.update {
                it.copy(
                    routineNote = "",
                    focusKeywords = "",
                    preferredSleepHour = 22,
                    preferredWakeHour = 5,
                    statusMessage = "ব্যক্তিগত প্রসঙ্গ মুছে ফেলা হয়েছে",
                )
            }
        }
    }

    fun setBackgroundMode(mode: BackgroundUpdateMode) {
        viewModelScope.launch {
            val current = prefsRepository.getWidgetConfigSnapshot()
            prefsRepository.saveWidgetConfig(current.copy(backgroundMode = mode))
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(backgroundMode = mode) }
        }
    }

    fun resetLearnedPreferences() {
        viewModelScope.launch {
            duaRepository.resetLearningData()
            _uiState.update { it.copy(statusMessage = "শেখা পছন্দ ও ইতিহাস রিসেট করা হয়েছে") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private data class SettingsSnapshot(
        val themeMode: AppThemeMode,
        val ai: AiApiSettings,
        val ctx: PersonalContextConfig,
        val bgMode: BackgroundUpdateMode,
        val profiles: List<PreferenceProfileEntity>,
    )

    companion object {
        fun factory(app: AdaptiveDuaApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        appContext = app.applicationContext,
                        duaRepository = app.duaRepository,
                        recommendationRepository = app.recommendationRepository,
                        prefsRepository = app.prefsRepository,
                    ) as T
                }
            }
    }
}
