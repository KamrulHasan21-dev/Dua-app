package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.audio.BengaliVoiceTestState
import com.example.data.backup.BackupExportResult
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupRestoreResult
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.RestoreConflictStrategy
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.prefs.AiApiSettings
import com.example.data.local.prefs.AiManagedSettingsMeta
import com.example.data.local.prefs.BengaliCloudVoiceOption
import com.example.data.local.prefs.BengaliCloudVoiceSettings
import com.example.data.local.prefs.SleepScheduleConfig
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AiConnectionTestResult
import com.example.data.repository.DuaRepository
import com.example.data.repository.OnlineSyncResult
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UmmahApiRepository
import com.example.data.repository.UmmahSyncOutcome
import com.example.data.repository.UserDuaAddResult
import com.example.domain.recommendation.SleepWindowEvaluator
import com.example.ui.theme.AppThemeMode
import com.example.widget.WidgetUpdater
import com.example.worker.RotationScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class SettingsUiState(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val refreshIntervalMinutes: Int = RotationScheduler.DEFAULT_INTERVAL_MINUTES,
    val refreshIntervalError: String? = null,
    val sleepSchedule: SleepScheduleConfig = SleepScheduleConfig(),
    val aiManagedMeta: AiManagedSettingsMeta = AiManagedSettingsMeta(),
    val aiProtocol: String = "OpenAI-Compatible",
    val baseUrl: String = "",
    val modelName: String = "",
    val apiKeyInput: String = "",
    val hasStoredApiKey: Boolean = false,
    val isEditingApi: Boolean = true,
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestSuccess: Boolean? = null,
    val learnedProfiles: List<PreferenceProfileEntity> = emptyList(),
    val isBackupBusy: Boolean = false,
    val pendingRestoreValidation: BackupValidationResult.Valid? = null,
    val syncSources: List<DuaSyncSourceEntity> = emptyList(),
    val ummahSyncSummary: String? = null,
    val isSyncingOnline: Boolean = false,
    val statusMessage: String? = null,
    val voiceSettings: com.example.data.local.prefs.VoiceSettings = com.example.data.local.prefs.VoiceSettings(),
    val cloudVoiceSettings: BengaliCloudVoiceSettings = BengaliCloudVoiceSettings(),
    val cloudVoiceKeyInput: String = "",
    val cloudVoiceRegionInput: String = BengaliCloudVoiceSettings.DEFAULT_REGION,
    val cloudVoiceNameInput: String = BengaliCloudVoiceOption.DEFAULT_VOICE,
    val availableCloudVoices: List<BengaliCloudVoiceOption> = BengaliCloudVoiceOption.VERIFIED_BN_BD_VOICES,
    val isFetchingCloudVoices: Boolean = false,
    val voiceTestState: BengaliVoiceTestState = BengaliVoiceTestState(),
    val hostedServerUrlInput: String = "",
    val hostedServerTesting: Boolean = false,
    val hostedServerTestMessage: String? = null,
    val hostedServerTestSuccess: Boolean? = null,
    val mp3QuranReciters: List<com.example.data.remote.sources.Mp3QuranReciter> = emptyList(),
    val isLoadingMp3QuranReciters: Boolean = false,
    val audioCacheBytes: Long = 0L,
    val aiBubbleEnabled: Boolean = true,
    val sleepTimerDefaultKey: String = "OFF",
)

class SettingsViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val recommendationRepository: RecommendationRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val backupManager: BackupManager,
    private val ummahApiRepository: UmmahApiRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            duaRepository.ensureSeededIfFirstLaunch()
        }
        viewModelScope.launch {
            combine(
                prefsRepository.themeMode,
                prefsRepository.aiSettings,
                duaRepository.preferenceProfiles,
                prefsRepository.widgetConfig,
                prefsRepository.sleepSchedule,
                prefsRepository.aiManagedMeta,
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val theme = values[0] as AppThemeMode
                val ai = values[1] as AiApiSettings
                @Suppress("UNCHECKED_CAST")
                val profiles = values[2] as List<PreferenceProfileEntity>
                val wCfg = values[3] as com.example.data.local.prefs.WidgetConfig
                val sleep = values[4] as SleepScheduleConfig
                val aiMeta = values[5] as AiManagedSettingsMeta
                SettingsSnapshot(
                    themeMode = theme,
                    ai = ai,
                    profiles = profiles,
                    refreshIntervalMinutes = wCfg.refreshIntervalMinutes,
                    sleepSchedule = sleep,
                    aiManagedMeta = aiMeta,
                )
            }.collect { snap ->
                _uiState.update { state ->
                    val firstInit = state.baseUrl.isEmpty() && state.modelName.isEmpty() && !state.hasStoredApiKey
                    state.copy(
                        themeMode = snap.themeMode,
                        refreshIntervalMinutes = snap.refreshIntervalMinutes,
                        sleepSchedule = snap.sleepSchedule,
                        aiManagedMeta = snap.aiManagedMeta,
                        aiProtocol = if (firstInit) snap.ai.protocol else state.aiProtocol,
                        baseUrl = if (firstInit) snap.ai.baseUrl else state.baseUrl,
                        modelName = if (firstInit) snap.ai.modelName else state.modelName,
                        hasStoredApiKey = snap.ai.encryptedApiKey.isNotBlank(),
                        isEditingApi = if (firstInit) !snap.ai.isConfigured else state.isEditingApi,
                        learnedProfiles = snap.profiles,
                    )
                }
            }
        }
        viewModelScope.launch {
            duaRepository.syncSources.collect { sources ->
                val ummahSrc = sources.firstOrNull { it.url == UmmahApiRepository.UMMAH_API_SOURCE_KEY }
                _uiState.update {
                    it.copy(
                        syncSources = sources,
                        ummahSyncSummary = ummahSrc?.lastStatus,
                    )
                }
            }
        }
        viewModelScope.launch {
            var initializedHostedUrl = false
            prefsRepository.voiceSettings.collect { vs ->
                val syncUrl = !initializedHostedUrl
                initializedHostedUrl = true
                _uiState.update {
                    it.copy(
                        voiceSettings = vs,
                        hostedServerUrlInput = if (syncUrl) vs.hostedBengaliAudioBaseUrl else it.hostedServerUrlInput,
                    )
                }
                if (vs.mp3QuranFullSurahMode && _uiState.value.mp3QuranReciters.isEmpty()) {
                    loadMp3QuranRecitersIfNeeded()
                }
            }
        }
        viewModelScope.launch {
            prefsRepository.aiBubbleSettings.collect { bs ->
                _uiState.update { it.copy(aiBubbleEnabled = bs.enabled) }
            }
        }
        viewModelScope.launch {
            prefsRepository.sleepTimerDefaultKey.collect { key ->
                _uiState.update { it.copy(sleepTimerDefaultKey = key) }
            }
        }
        viewModelScope.launch {
            var initializedCloudInputs = false
            prefsRepository.bengaliCloudVoiceSettings.collect { cfg ->
                _uiState.update { state ->
                    val syncInputs = !initializedCloudInputs
                    initializedCloudInputs = true
                    state.copy(
                        cloudVoiceSettings = cfg,
                        cloudVoiceRegionInput = if (syncInputs) cfg.region else state.cloudVoiceRegionInput,
                        cloudVoiceNameInput = if (syncInputs) cfg.voiceName else state.cloudVoiceNameInput,
                    )
                }
            }
        }
        val app = appContext as? AdaptiveDuaApplication
        if (app != null) {
            viewModelScope.launch {
                app.playbackManager.voiceTestState.collect { vt ->
                    _uiState.update { it.copy(voiceTestState = vt) }
                }
            }
        }
        refreshAudioCacheSize()
    }

    fun updateCloudVoiceFields(
        keyInput: String = _uiState.value.cloudVoiceKeyInput,
        regionInput: String = _uiState.value.cloudVoiceRegionInput,
        voiceName: String = _uiState.value.cloudVoiceNameInput,
    ) {
        _uiState.update {
            it.copy(
                cloudVoiceKeyInput = keyInput,
                cloudVoiceRegionInput = regionInput,
                cloudVoiceNameInput = voiceName,
            )
        }
    }

    fun saveCloudVoiceConfig() {
        val state = _uiState.value
        val region = BengaliCloudVoiceSettings.sanitizeRegion(state.cloudVoiceRegionInput)
        if (region.isBlank()) {
            _uiState.update { it.copy(statusMessage = "সঠিক Azure রিজিয়ন দিন (যেমন southeastasia)") }
            return
        }
        if (!state.cloudVoiceSettings.isConfigured && state.cloudVoiceKeyInput.isBlank()) {
            _uiState.update { it.copy(statusMessage = "Azure Speech কী দিন") }
            return
        }
        viewModelScope.launch {
            prefsRepository.saveBengaliCloudVoiceConfig(
                region = region,
                voiceName = state.cloudVoiceNameInput,
                rawApiKey = state.cloudVoiceKeyInput.ifBlank { null },
            )
            _uiState.update {
                it.copy(
                    cloudVoiceKeyInput = "",
                    cloudVoiceRegionInput = region,
                    statusMessage = "বাংলা ক্লাউড ভয়েস কনফিগারেশন এনক্রিপ্ট করে সংরক্ষিত হয়েছে",
                )
            }
        }
    }

    fun clearCloudVoiceKey() {
        viewModelScope.launch {
            prefsRepository.clearBengaliCloudVoiceKey()
            _uiState.update {
                it.copy(
                    cloudVoiceKeyInput = "",
                    statusMessage = "ক্লাউড ভয়েস কী মুছে ফেলা হয়েছে",
                )
            }
        }
    }

    fun verifyCloudVoices() {
        val app = appContext as? AdaptiveDuaApplication ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingCloudVoices = true) }
            val result = app.azureCloudBengaliVoiceProvider.fetchAvailableBnBdVoices()
            result.onSuccess { list ->
                _uiState.update { state ->
                    val nextVoice = if (list.any { it.shortName == state.cloudVoiceNameInput }) {
                        state.cloudVoiceNameInput
                    } else {
                        list.firstOrNull()?.shortName ?: BengaliCloudVoiceOption.DEFAULT_VOICE
                    }
                    state.copy(
                        isFetchingCloudVoices = false,
                        availableCloudVoices = list,
                        cloudVoiceNameInput = nextVoice,
                        statusMessage = "${list.size}টি বাংলা (bn-BD) ক্লাউড ভয়েস যাচাই হয়েছে",
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingCloudVoices = false,
                        statusMessage = err.message ?: "ভয়েস তালিকা যাচাই করা যায়নি",
                    )
                }
            }
        }
    }

    fun resetCloudVoiceUsage() {
        viewModelScope.launch {
            prefsRepository.resetBengaliCloudVoiceUsage(
                com.example.audio.BengaliVoiceCache.currentMonthKey(),
            )
            _uiState.update { it.copy(statusMessage = "মাসিক ব্যবহার কাউন্টার রিসেট হয়েছে") }
        }
    }

    fun testBengaliVoice() {
        val app = appContext as? AdaptiveDuaApplication ?: return
        app.playbackManager.testBengaliVoice()
    }

    fun updateHostedServerUrl(url: String) {
        _uiState.update {
            it.copy(
                hostedServerUrlInput = url,
                hostedServerTestMessage = null,
                hostedServerTestSuccess = null,
            )
        }
    }

    fun saveHostedServerUrl() {
        val raw = _uiState.value.hostedServerUrlInput.trim()
        val normalized = com.example.data.remote.sources.HostedBengaliAudioProvider.normalizeBaseUrl(raw)
        if (raw.isNotBlank() && normalized.isBlank()) {
            _uiState.update {
                it.copy(
                    hostedServerTestSuccess = false,
                    hostedServerTestMessage = "সঠিক HTTP/HTTPS সার্ভার URL দিন",
                )
            }
            return
        }
        if (com.example.data.remote.sources.HostedBengaliAudioProvider.isQuranJsonCatalogHost(normalized)) {
            _uiState.update {
                it.copy(
                    hostedServerTestSuccess = false,
                    hostedServerTestMessage = com.example.data.remote.sources.HostedBengaliAudioProvider.QURAN_JSON_HELP_BN,
                )
            }
            return
        }
        viewModelScope.launch {
            val next = _uiState.value.voiceSettings.copy(hostedBengaliAudioBaseUrl = normalized)
            prefsRepository.saveVoiceSettings(next)
            val app = appContext as? AdaptiveDuaApplication
            app?.hostedBengaliAudioProvider?.clearCache()
            _uiState.update {
                it.copy(
                    voiceSettings = next,
                    hostedServerUrlInput = normalized,
                    statusMessage = if (normalized.isBlank()) {
                        "বাংলা অডিও সার্ভার মুছে ফেলা হয়েছে"
                    } else {
                        "বাংলা অডিও সার্ভার সংরক্ষিত হয়েছে"
                    },
                )
            }
        }
    }

    fun testHostedServer() {
        val app = appContext as? AdaptiveDuaApplication ?: return
        val raw = _uiState.value.hostedServerUrlInput.trim()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    hostedServerTesting = true,
                    hostedServerTestMessage = null,
                    hostedServerTestSuccess = null,
                )
            }
            val result = app.hostedBengaliAudioProvider.testServer(raw)
            _uiState.update {
                it.copy(
                    hostedServerTesting = false,
                    hostedServerTestSuccess = result.ok,
                    hostedServerTestMessage = result.messageBn,
                )
            }
        }
    }

    fun loadMp3QuranRecitersIfNeeded() {
        val app = appContext as? AdaptiveDuaApplication ?: return
        if (_uiState.value.isLoadingMp3QuranReciters || _uiState.value.mp3QuranReciters.isNotEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingMp3QuranReciters = true) }
            val list = runCatching { app.mp3QuranSource.fetchReciters() }.getOrDefault(emptyList())
            _uiState.update {
                it.copy(
                    isLoadingMp3QuranReciters = false,
                    mp3QuranReciters = list,
                )
            }
        }
    }

    fun setSleepTimerDefault(key: String) {
        viewModelScope.launch {
            prefsRepository.saveSleepTimerDefaultKey(key)
            _uiState.update {
                it.copy(
                    sleepTimerDefaultKey = key,
                    statusMessage = "ঘুমের টাইমার ডিফল্ট সংরক্ষিত হয়েছে",
                )
            }
        }
    }

    fun updateVoiceSettings(transform: (com.example.data.local.prefs.VoiceSettings) -> com.example.data.local.prefs.VoiceSettings) {
        viewModelScope.launch {
            val prev = _uiState.value.voiceSettings
            val next = transform(prev)
            prefsRepository.saveVoiceSettings(next)
            _uiState.update { it.copy(voiceSettings = next) }
            val app = appContext as? AdaptiveDuaApplication
            app?.playbackManager?.reloadSettings(
                reciterChanged = prev.quranReciter != next.quranReciter || prev.reciterId != next.reciterId,
            )
        }
    }

    fun clearAudioCache() {
        viewModelScope.launch(Dispatchers.IO) {
            com.example.audio.DuaAudioCache.clearCache(appContext)
            val bytes = com.example.audio.DuaAudioCache.cacheUsageBytes(appContext)
            _uiState.update {
                it.copy(
                    audioCacheBytes = bytes,
                    statusMessage = "অডিও ক্যাশ পরিষ্কার করা হয়েছে",
                )
            }
        }
    }

    fun refreshAudioCacheSize() {
        viewModelScope.launch(Dispatchers.IO) {
            val bytes = com.example.audio.DuaAudioCache.cacheUsageBytes(appContext)
            _uiState.update { it.copy(audioCacheBytes = bytes) }
        }
    }

    fun setAiBubbleEnabled(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepository.saveAiBubbleEnabled(enabled)
            _uiState.update { it.copy(aiBubbleEnabled = enabled) }
        }
    }

    fun applyRefreshInterval(rawMinutes: Int) {
        if (rawMinutes < RotationScheduler.MIN_INTERVAL_MINUTES) {
            _uiState.update { it.copy(refreshIntervalError = "সর্বনিম্ন ১৫ মিনিট") }
            return
        }
        if (rawMinutes > RotationScheduler.MAX_INTERVAL_MINUTES) {
            _uiState.update { it.copy(refreshIntervalError = "সর্বোচ্চ ১৪৪০ মিনিট (২৪ ঘণ্টা)") }
            return
        }
        _uiState.update { it.copy(refreshIntervalError = null) }
        viewModelScope.launch {
            val applied = RotationScheduler.apply(
                context = appContext,
                minutes = rawMinutes,
                prefsRepo = prefsRepository,
                setByAi = false,
            )
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    refreshIntervalMinutes = applied,
                    statusMessage = "রিফ্রেশ সময় প্রতি ~$applied মিনিটে সেট করা হয়েছে",
                )
            }
        }
    }

    fun clearRefreshIntervalError() {
        _uiState.update { it.copy(refreshIntervalError = null) }
    }

    fun resetRefreshIntervalToDefault() {
        viewModelScope.launch {
            prefsRepository.resetAiIntervalFlag()
            RotationScheduler.apply(
                context = appContext,
                minutes = RotationScheduler.DEFAULT_INTERVAL_MINUTES,
                prefsRepo = prefsRepository,
                setByAi = false,
            )
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    refreshIntervalMinutes = RotationScheduler.DEFAULT_INTERVAL_MINUTES,
                    refreshIntervalError = null,
                    statusMessage = "রিফ্রেশ সময় ডিফল্ট ২০ মিনিটে রিসেট হয়েছে",
                )
            }
        }
    }

    fun updateSleepSchedule(enabled: Boolean, startHHmm: String, endHHmm: String) {
        if (!SleepWindowEvaluator.isValidHHmm(startHHmm) || !SleepWindowEvaluator.isValidHHmm(endHHmm)) {
            _uiState.update { it.copy(statusMessage = "সময় HH:mm ফরম্যাটে দিন (যেমন 22:30)") }
            return
        }
        viewModelScope.launch {
            prefsRepository.saveSleepSchedule(
                SleepScheduleConfig(enabled = enabled, startHHmm = startHHmm.trim(), endHHmm = endHHmm.trim()),
                setByAi = false,
            )
            _uiState.update { it.copy(statusMessage = "ঘুমের শিডিউল আপডেট হয়েছে") }
        }
    }

    fun resetSleepSchedule() {
        viewModelScope.launch {
            prefsRepository.resetSleepSchedule()
            _uiState.update { it.copy(statusMessage = "ঘুমের শিডিউল রিসেট করা হয়েছে") }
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
        val normalizedUrl = com.example.data.remote.OpenAiCompatibleProvider
            .normalizeBaseUrl(state.baseUrl)
            ?: state.baseUrl.trim().trimEnd('/')
        val normalizedModel = com.example.data.remote.OpenAiCompatibleProvider
            .normalizeModelName(state.modelName)
        viewModelScope.launch {
            prefsRepository.saveAiApiConfig(
                protocol = state.aiProtocol,
                baseUrl = normalizedUrl,
                modelName = normalizedModel,
                rawApiKey = state.apiKeyInput.trim().ifBlank { null },
                aiEnabled = true,
            )
            _uiState.update {
                it.copy(
                    baseUrl = normalizedUrl,
                    modelName = normalizedModel,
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
        val normalizedUrl = com.example.data.remote.OpenAiCompatibleProvider
            .normalizeBaseUrl(state.baseUrl)
            ?: state.baseUrl.trim()
        val normalizedModel = com.example.data.remote.OpenAiCompatibleProvider
            .normalizeModelName(state.modelName)
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    baseUrl = normalizedUrl,
                    modelName = normalizedModel,
                    isTestingConnection = true,
                    connectionTestMessage = null,
                )
            }
            val result = recommendationRepository.testAiConnection(
                protocol = state.aiProtocol,
                baseUrl = normalizedUrl,
                rawApiKey = state.apiKeyInput.trim(),
                modelName = normalizedModel,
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
                    isEditingApi = true,
                    connectionTestMessage = null,
                    statusMessage = "API কনফিগারেশন মুছে ফেলা হয়েছে — লোকাল ইঞ্জিন সচল থাকবে",
                )
            }
        }
    }

    fun resetLearnedPreferences() {
        viewModelScope.launch {
            duaRepository.resetLearningData()
            _uiState.update { it.copy(statusMessage = "শেখা পছন্দ ও ইতিহাস রিসেট করা হয়েছে") }
        }
    }

    // Encrypted Backup & Restore
    fun exportEncryptedBackupToUri(uri: Uri, passphrase: String, includeApiKey: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            when (val res = backupManager.createEncryptedBackup(passphrase, includeApiKey)) {
                is BackupExportResult.Success -> {
                    val wroteOk = withContext(Dispatchers.IO) {
                        try {
                            appContext.contentResolver.openOutputStream(uri)?.use { out ->
                                out.write(res.archiveBytes)
                            } != null
                        } catch (_: Exception) {
                            false
                        }
                    }
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            statusMessage = if (wroteOk) {
                                "সুরক্ষিত ব্যাকআপ সংরক্ষিত (${res.manifest.duaCount} দোয়া, ${res.manifest.backgroundCount} ব্যাকগ্রাউন্ড)"
                            } else {
                                "ফাইলে ব্যাকআপ লেখা যায়নি"
                            },
                        )
                    }
                }
                is BackupExportResult.Error -> {
                    _uiState.update { it.copy(isBackupBusy = false, statusMessage = res.message) }
                }
            }
        }
    }

    fun inspectBackupFromUri(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            val bytes = withContext(Dispatchers.IO) {
                try {
                    appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                } catch (_: Exception) {
                    null
                }
            }
            if (bytes == null) {
                _uiState.update { it.copy(isBackupBusy = false, statusMessage = "ব্যাকআপ ফাইল পড়া যায়নি") }
                return@launch
            }
            when (val validation = backupManager.inspectAndValidateBackup(bytes, passphrase)) {
                is BackupValidationResult.Valid -> {
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            pendingRestoreValidation = validation,
                        )
                    }
                }
                is BackupValidationResult.Invalid -> {
                    _uiState.update {
                        it.copy(isBackupBusy = false, statusMessage = validation.errorMessage)
                    }
                }
            }
        }
    }

    fun confirmRestoreBackup(strategy: RestoreConflictStrategy) {
        val validated = _uiState.value.pendingRestoreValidation ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isBackupBusy = true) }
            when (val res = backupManager.restoreBackup(validated, strategy)) {
                is BackupRestoreResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isBackupBusy = false,
                            pendingRestoreValidation = null,
                            statusMessage = "পুনরুদ্ধার সম্পন্ন (${res.restoredDuas} দোয়া, ${res.restoredBackgrounds} ব্যাকগ্রাউন্ড)",
                        )
                    }
                }
                is BackupRestoreResult.Error -> {
                    _uiState.update {
                        it.copy(isBackupBusy = false, statusMessage = res.message)
                    }
                }
            }
        }
    }

    fun dismissRestoreConfirmation() {
        _uiState.update { it.copy(pendingRestoreValidation = null) }
    }

    // Secondary Catalog Sync & Import Controls
    fun syncUmmahApi(force: Boolean = true) {
        val repo = ummahApiRepository ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingOnline = true) }
            val msg = when (val res = repo.syncFullCatalog(force = force)) {
                is UmmahSyncOutcome.Success ->
                    "UmmahAPI সিঙ্ক সম্পন্ন: মোট ${res.fetchedCount} (${res.newlyAddedCount} নতুন, ${res.updatedCount} আপডেট)"
                is UmmahSyncOutcome.SkippedFresh ->
                    "UmmahAPI ইতিমধ্যেই আপ-টু-ডেট (${res.providerTotalCount}টি দোয়া ক্যাশ করা আছে)"
                is UmmahSyncOutcome.Error -> res.message
            }
            _uiState.update { it.copy(isSyncingOnline = false, statusMessage = msg) }
        }
    }

    fun syncOnlineSource(rawUrl: String, sourceName: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingOnline = true) }
            val result = duaRepository.syncOnlineDuaSource(rawUrl, sourceName)
            val msg = when (result) {
                is OnlineSyncResult.Success -> {
                    val r = result.report
                    "‘${result.source.name}’ সিঙ্ক সম্পন্ন: ${r.imported.size} নতুন, ${r.duplicateCount} ডুপ্লিকেট বাদ"
                }
                is OnlineSyncResult.Error -> result.message
            }
            _uiState.update { it.copy(isSyncingOnline = false, statusMessage = msg) }
        }
    }

    fun importVerifiedJsonFromUri(uri: Uri) {
        viewModelScope.launch {
            val raw = withContext(Dispatchers.IO) {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }
            if (raw == null) {
                _uiState.update { it.copy(statusMessage = "ফাইল পড়া যায়নি") }
                return@launch
            }
            val report = duaRepository.importVerifiedJson(raw)
            val msg = when {
                report.errorMessage != null -> report.errorMessage
                report.duplicateCount > 0 || report.rejectedCount > 0 ->
                    "${report.imported.size} নতুন (${report.duplicateCount} ডুপ্লিকেট, ${report.rejectedCount} অযাচাইকৃত বাদ)"
                else -> "${report.imported.size}টি যাচাইকৃত দোয়া সফলভাবে যোগ হয়েছে"
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    fun addUserDua(
        titleBn: String,
        arabicText: String,
        bengaliPronunciation: String,
        bengaliMeaning: String,
        englishTranslation: String,
        sourceNote: String,
        category: String,
    ) {
        viewModelScope.launch {
            val res = duaRepository.addUserDua(
                titleBn = titleBn,
                arabicText = arabicText,
                bengaliPronunciation = bengaliPronunciation,
                bengaliMeaning = bengaliMeaning,
                englishTranslation = englishTranslation,
                sourceNote = sourceNote,
                category = category,
            )
            val msg = when (res) {
                is UserDuaAddResult.Added -> "ব্যক্তিগত দোয়া যুক্ত হয়েছে"
                is UserDuaAddResult.Duplicate -> res.reason
                is UserDuaAddResult.Invalid -> res.reason
            }
            _uiState.update { it.copy(statusMessage = msg) }
        }
    }

    fun restoreDefaultVerifiedDuas() {
        viewModelScope.launch {
            duaRepository.restoreVerifiedSeedDuas()
            recommendationRepository.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(statusMessage = "মূল যাচাইকৃত দোয়া সংগ্রহ পুনরুদ্ধার করা হয়েছে") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private data class SettingsSnapshot(
        val themeMode: AppThemeMode,
        val ai: AiApiSettings,
        val profiles: List<PreferenceProfileEntity>,
        val refreshIntervalMinutes: Int,
        val sleepSchedule: SleepScheduleConfig,
        val aiManagedMeta: AiManagedSettingsMeta,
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
                        backupManager = app.backupManager,
                        ummahApiRepository = app.ummahApiRepository,
                    ) as T
                }
            }
    }
}
