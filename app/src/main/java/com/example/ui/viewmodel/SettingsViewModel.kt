package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.backup.BackupExportResult
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupRestoreResult
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.RestoreConflictStrategy
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.prefs.AiApiSettings
import com.example.data.local.prefs.AppBehaviorConfig
import com.example.data.local.prefs.PersonalContextConfig
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AiConnectionTestResult
import com.example.data.repository.DuaRepository
import com.example.data.repository.OnlineSyncResult
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UmmahApiRepository
import com.example.data.repository.UmmahSyncOutcome
import com.example.data.repository.UserDuaAddResult
import com.example.domain.recommendation.BedtimeProtectionEngine
import com.example.ui.theme.AppThemeMode
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val appBehavior: AppBehaviorConfig = AppBehaviorConfig(),
    val isCurrentlyInBedtimeProtection: Boolean = false,
    val hasLearnedOrConfiguredBedtimeSchedule: Boolean = false,
    val recommendedBedtimeHours: Pair<Int, Int> = 22 to 5,
    val availableSleepingDuas: List<DuaEntity> = emptyList(),
    val learnedProfiles: List<PreferenceProfileEntity> = emptyList(),
    val isBackupBusy: Boolean = false,
    val pendingRestoreValidation: BackupValidationResult.Valid? = null,
    val syncSources: List<DuaSyncSourceEntity> = emptyList(),
    val ummahSyncSummary: String? = null,
    val isSyncingOnline: Boolean = false,
    val statusMessage: String? = null,
)

class SettingsViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val recommendationRepository: RecommendationRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val backupManager: BackupManager,
    private val bedtimeEngine: BedtimeProtectionEngine = BedtimeProtectionEngine(),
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
                prefsRepository.personalContext,
                prefsRepository.appBehaviorConfig,
            ) { theme, ai, ctx, behavior ->
                PrefsTuple(theme, ai, ctx, behavior)
            }.combine(duaRepository.preferenceProfiles) { prefsTuple, profiles ->
                prefsTuple to profiles
            }.combine(duaRepository.verifiedDuas) { (prefsTuple, profiles), verifiedDuas ->
                val recentFeedback = duaRepository.getRecentFeedback(50)
                val bedtimeStatus = bedtimeEngine.evaluate(
                    behavior = prefsTuple.behavior,
                    personalContext = prefsTuple.ctx,
                    verifiedDuas = verifiedDuas,
                    recentFeedback = recentFeedback,
                )
                val sleepCandidates = verifiedDuas.filter {
                    val tags = it.tagSet()
                    tags.contains("sleep") || tags.contains("bedtime") || tags.contains("night")
                }.ifEmpty { verifiedDuas }
                SettingsSnapshot(
                    themeMode = prefsTuple.themeMode,
                    ai = prefsTuple.ai,
                    ctx = prefsTuple.ctx,
                    behavior = prefsTuple.behavior,
                    profiles = profiles,
                    isBedtimeActive = bedtimeStatus.isProtectionActive,
                    hasBedtimeSchedule = bedtimeStatus.hasLearnedOrConfiguredSchedule,
                    recommendedHours = bedtimeStatus.recommendedStartHour to bedtimeStatus.recommendedEndHour,
                    sleepingDuas = sleepCandidates,
                )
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
                        appBehavior = snap.behavior,
                        isCurrentlyInBedtimeProtection = snap.isBedtimeActive,
                        hasLearnedOrConfiguredBedtimeSchedule = snap.hasBedtimeSchedule,
                        recommendedBedtimeHours = snap.recommendedHours,
                        availableSleepingDuas = snap.sleepingDuas,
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

    // App-Open / Unlock Refresh & Bedtime Protection Controls
    fun toggleChangeDuaOnAppOpen(enabled: Boolean) {
        viewModelScope.launch {
            val next = _uiState.value.appBehavior.copy(changeDuaOnAppOpen = enabled)
            prefsRepository.saveAppBehavior(next)
            _uiState.update {
                it.copy(
                    appBehavior = next,
                    statusMessage = if (enabled) "অ্যাপ খুললে নতুন দোয়া সক্রিয় হয়েছে" else "অ্যাপ খুললে পরিবর্তন বন্ধ করা হয়েছে",
                )
            }
        }
    }

    fun toggleRefreshOnDeviceUnlock(enabled: Boolean) {
        viewModelScope.launch {
            val next = _uiState.value.appBehavior.copy(refreshOnDeviceUnlock = enabled)
            prefsRepository.saveAppBehavior(next)
            _uiState.update {
                it.copy(
                    appBehavior = next,
                    statusMessage = if (enabled) "ফোন আনলক করলে উইজেট যাচাই ও আপডেট হবে" else "আনলক রিফ্রেশ বন্ধ করা হয়েছে",
                )
            }
        }
    }

    fun toggleBedtimeProtection(enabled: Boolean) {
        viewModelScope.launch {
            val next = _uiState.value.appBehavior.copy(bedtimeProtectionEnabled = enabled)
            prefsRepository.saveAppBehavior(next)
            recommendationRepository.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
        }
    }

    fun toggleBedtimeOverride(overrideActive: Boolean) {
        viewModelScope.launch {
            val next = _uiState.value.appBehavior.copy(bedtimeOverrideActive = overrideActive)
            prefsRepository.saveAppBehavior(next)
            if (overrideActive) {
                recommendationRepository.getOrComputeCurrentDua(forceRefresh = true, allowAiCall = false)
            } else {
                recommendationRepository.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            }
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    statusMessage = if (overrideActive) {
                        "ঘুমের সুরক্ষা সাময়িক ওভাররাইড করা হয়েছে"
                    } else {
                        "ঘুমের সুরক্ষা পুনরায় কার্যকর হয়েছে"
                    },
                )
            }
        }
    }

    fun updateBedtimeWindow(startHour: Int, endHour: Int) {
        viewModelScope.launch {
            val next = _uiState.value.appBehavior.copy(
                bedtimeStartHour = startHour.coerceIn(0, 23),
                bedtimeEndHour = endHour.coerceIn(0, 23),
                bedtimeHasCustomSchedule = true,
            )
            prefsRepository.saveAppBehavior(next)
            recommendationRepository.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(statusMessage = "বেডটাইম সময়সূচি সংরক্ষিত হয়েছে") }
        }
    }

    fun applyAiRecommendedBedtimeHours() {
        val (recStart, recEnd) = bedtimeEngine.recommendBedtimeHours(
            PersonalContextConfig(
                routineNote = _uiState.value.routineNote,
                preferredSleepHour = _uiState.value.preferredSleepHour,
                preferredWakeHour = _uiState.value.preferredWakeHour,
                focusKeywords = _uiState.value.focusKeywords,
                hasUserConfiguredSleepSchedule = true,
            ),
        )
        updateBedtimeWindow(recStart, recEnd)
    }

    fun clearCustomBedtimeSchedule() {
        viewModelScope.launch {
            val next = _uiState.value.appBehavior.copy(bedtimeHasCustomSchedule = false)
            prefsRepository.saveAppBehavior(next)
            recommendationRepository.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(statusMessage = "কাস্টম বেডটাইম সময় মুছে অভ্যাস-ভিত্তিক মোডে ফেরানো হয়েছে") }
        }
    }

    fun selectBedtimeDua(duaId: String) {
        viewModelScope.launch {
            val next = _uiState.value.appBehavior.copy(bedtimeDuaId = duaId)
            prefsRepository.saveAppBehavior(next)
            recommendationRepository.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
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
                    hasUserConfiguredSleepSchedule = s.routineNote.isNotBlank() || s.focusKeywords.isNotBlank(),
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

    // Secondary Catalog Sync & Import Controls (moved from Library UI to Settings)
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

    private data class PrefsTuple(
        val themeMode: AppThemeMode,
        val ai: AiApiSettings,
        val ctx: PersonalContextConfig,
        val behavior: AppBehaviorConfig,
    )

    private data class SettingsSnapshot(
        val themeMode: AppThemeMode,
        val ai: AiApiSettings,
        val ctx: PersonalContextConfig,
        val behavior: AppBehaviorConfig,
        val profiles: List<PreferenceProfileEntity>,
        val isBedtimeActive: Boolean,
        val hasBedtimeSchedule: Boolean,
        val recommendedHours: Pair<Int, Int>,
        val sleepingDuas: List<DuaEntity>,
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
                        bedtimeEngine = app.bedtimeProtectionEngine,
                        ummahApiRepository = app.ummahApiRepository,
                    ) as T
                }
            }
    }
}
