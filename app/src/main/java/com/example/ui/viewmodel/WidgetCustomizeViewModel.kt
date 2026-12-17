package com.example.ui.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.local.prefs.WidgetConfig
import com.example.data.local.prefs.WidgetFontWeight
import com.example.data.local.prefs.WidgetLanguageMode
import com.example.data.local.prefs.WidgetSizePreset
import com.example.data.local.prefs.WidgetTextAlign
import com.example.data.repository.BackgroundRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.OnlineBackgroundImportResult
import com.example.domain.model.ContextTimeSlot
import com.example.widget.WidgetUpdater
import com.example.worker.WidgetRefreshScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

enum class CustomizeTab(val index: Int) {
    CONTENT(0),
    DESIGN(1),
    AI(2),
}

data class WidgetCustomizeUiState(
    val draftConfig: WidgetConfig = WidgetConfig(),
    val previewDua: DuaEntity? = null,
    val categories: List<String> = emptyList(),
    val backgrounds: List<BackgroundItemEntity> = emptyList(),
    val activeTab: CustomizeTab = CustomizeTab.CONTENT,
    val aiEnabled: Boolean = false,
    val personalizationEnabled: Boolean = true,
    val previewWidthDp: Float = 290f,
    val previewHeightDp: Float = 165f,
    val isImportingOnlineBg: Boolean = false,
    val statusMessage: String? = null,
    val isSaving: Boolean = false,
)

class WidgetCustomizeViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val backgroundRepository: BackgroundRepository,
    private val prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WidgetCustomizeUiState())
    val uiState: StateFlow<WidgetCustomizeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            duaRepository.ensureSeededIfFirstLaunch()
            backgroundRepository.ensureSeededIfFirstLaunch()
            val initialConfig = prefsRepository.widgetConfig.first()
            val aiSettings = prefsRepository.aiSettings.first()
            val (w, h) = defaultDimensionsForPreset(initialConfig.sizePreset)
            _uiState.update {
                it.copy(
                    draftConfig = initialConfig,
                    aiEnabled = aiSettings.aiEnabled,
                    personalizationEnabled = aiSettings.personalizationEnabled,
                    previewWidthDp = w,
                    previewHeightDp = h,
                )
            }
        }
        viewModelScope.launch {
            duaRepository.verifiedDuas.collect { duas ->
                val activeId = prefsRepository.getActiveDuaIdSnapshot()
                val preview = duas.firstOrNull { it.id == activeId } ?: duas.firstOrNull()
                _uiState.update { state ->
                    state.copy(
                        previewDua = preview,
                        categories = duas.map { it.category }.distinct().sorted(),
                    )
                }
            }
        }
        viewModelScope.launch {
            backgroundRepository.allBackgrounds.collect { bgList ->
                _uiState.update { it.copy(backgrounds = bgList) }
            }
        }
    }

    fun selectTab(tab: CustomizeTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateDraft(transform: (WidgetConfig) -> WidgetConfig) {
        _uiState.update { it.copy(draftConfig = transform(it.draftConfig)) }
    }

    fun setPreviewDimensions(widthDp: Float, heightDp: Float) {
        _uiState.update {
            it.copy(
                previewWidthDp = widthDp.coerceIn(110f, 340f),
                previewHeightDp = heightDp.coerceIn(100f, 280f),
            )
        }
    }

    fun setLanguageMode(mode: WidgetLanguageMode) {
        updateDraft { cfg ->
            cfg.copy(
                languageMode = mode,
                showEnglishTranslation = mode == WidgetLanguageMode.ARABIC_BENGALI_ENGLISH ||
                    mode == WidgetLanguageMode.BENGALI_ENGLISH,
            )
        }
    }

    fun setFontFamily(family: String) = updateDraft { it.copy(fontFamily = family) }
    fun setTextSize(sizeSp: Float) = updateDraft { it.copy(textSizeSp = sizeSp.coerceIn(11f, 22f)) }
    fun setArabicTextSize(sizeSp: Float) = updateDraft { it.copy(arabicTextSizeSp = sizeSp.coerceIn(16f, 34f)) }
    fun setFontWeight(weight: WidgetFontWeight) = updateDraft { it.copy(fontWeight = weight) }
    fun setTextAlign(align: WidgetTextAlign) = updateDraft { it.copy(textAlign = align) }
    fun setTextColor(hex: Long) = updateDraft { it.copy(textColorHex = hex) }
    fun setBackgroundType(type: WidgetBackgroundType) = updateDraft { it.copy(backgroundType = type) }
    fun setGradient(startHex: Long, endHex: Long) = updateDraft {
        it.copy(backgroundType = WidgetBackgroundType.GRADIENT, gradientStartHex = startHex, gradientEndHex = endHex)
    }
    fun setSolidColor(hex: Long) = updateDraft {
        it.copy(backgroundType = WidgetBackgroundType.SOLID, solidColorHex = hex)
    }
    fun setBackgroundAlpha(alpha: Float) = updateDraft { it.copy(backgroundAlpha = alpha.coerceIn(0.35f, 1f)) }
    fun setCornerRadius(dp: Float) = updateDraft { it.copy(cornerRadiusDp = dp.coerceIn(8f, 32f)) }
    fun setSizePreset(preset: WidgetSizePreset) {
        val (w, h) = defaultDimensionsForPreset(preset)
        _uiState.update {
            it.copy(
                draftConfig = it.draftConfig.copy(sizePreset = preset),
                previewWidthDp = w,
                previewHeightDp = h,
            )
        }
    }

    fun setBackgroundMode(mode: BackgroundUpdateMode) = updateDraft { it.copy(backgroundMode = mode) }
    fun setDynamicBackgroundMode(mode: BackgroundUpdateMode) = updateDraft { it.copy(dynamicBackgroundMode = mode) }
    fun setAutoChangeBackgroundWithDua(enabled: Boolean) = updateDraft { it.copy(autoChangeBackgroundWithDua = enabled) }
    fun setManualCategory(category: String) = updateDraft { it.copy(manualCategory = category) }
    fun setRefreshIntervalMinutes(minutes: Int) = updateDraft { it.copy(refreshIntervalMinutes = minutes.coerceIn(15, 360)) }

    fun selectAndApplyCatalogBackground(bg: BackgroundItemEntity, lockManual: Boolean = false) {
        viewModelScope.launch {
            backgroundRepository.selectAndLockBackground(bg, lock = lockManual)
            val updated = prefsRepository.getWidgetConfigSnapshot()
            _uiState.update {
                it.copy(
                    draftConfig = updated,
                    statusMessage = if (lockManual) {
                        "‘${bg.title}’ ম্যানুয়ালি লক করা হয়েছে"
                    } else {
                        "‘${bg.title}’ ব্যাকগ্রাউন্ড হিসেবে নির্বাচিত"
                    },
                )
            }
            WidgetUpdater.updateAllWidgets(appContext)
        }
    }

    fun toggleBackgroundFavorite(bg: BackgroundItemEntity) {
        viewModelScope.launch {
            backgroundRepository.toggleFavorite(bg)
        }
    }

    fun pickRandomDynamicBackground() {
        viewModelScope.launch {
            val dua = _uiState.value.previewDua
            val chosen = backgroundRepository.selectAndApplyBackgroundForDua(
                dua = dua,
                timeSlot = ContextTimeSlot.current(),
                forceChange = true,
            )
            if (chosen != null) {
                val updated = prefsRepository.getWidgetConfigSnapshot()
                _uiState.update {
                    it.copy(
                        draftConfig = updated,
                        statusMessage = "নতুন ব্যাকগ্রাউন্ড: ${chosen.title}",
                    )
                }
                WidgetUpdater.updateAllWidgets(appContext)
            }
        }
    }

    fun importOnlineBackground(
        rawUrl: String,
        title: String,
        categoryTags: String,
        attribution: String,
        licenseInfo: String,
        isManifestJson: Boolean,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingOnlineBg = true) }
            val result = if (isManifestJson) {
                backgroundRepository.importOnlineManifestJson(rawUrl)
            } else {
                backgroundRepository.importOnlineImageUrl(
                    rawUrl = rawUrl,
                    title = title,
                    categoryTags = categoryTags,
                    attribution = attribution,
                    licenseInfo = licenseInfo,
                )
            }
            when (result) {
                is OnlineBackgroundImportResult.Success -> {
                    _uiState.update {
                        it.copy(isImportingOnlineBg = false, statusMessage = result.message)
                    }
                }
                is OnlineBackgroundImportResult.Error -> {
                    _uiState.update {
                        it.copy(isImportingOnlineBg = false, statusMessage = result.message)
                    }
                }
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

    fun importCustomBackgroundImage(uri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                copyAndCompressBackgroundImage(uri)
            }
            if (savedPath != null) {
                val item = backgroundRepository.registerUserPhotoBackground(savedPath)
                updateDraft {
                    it.copy(
                        backgroundType = WidgetBackgroundType.CUSTOM_IMAGE,
                        customImagePath = savedPath,
                        activeBackgroundId = item.id,
                    )
                }
                _uiState.update { it.copy(statusMessage = "কাস্টম ব্যাকগ্রাউন্ড ছবি ক্যাটালগে যুক্ত ও সেট করা হয়েছে") }
            } else {
                _uiState.update { it.copy(statusMessage = "ছবি লোড করা যায়নি") }
            }
        }
    }

    fun saveAndApply() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true) }
            val cfg = _uiState.value.draftConfig
            prefsRepository.saveWidgetConfig(cfg)
            WidgetRefreshScheduler.updatePeriodicInterval(appContext, cfg.refreshIntervalMinutes)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    isSaving = false,
                    statusMessage = "উইজেট সেটিংস সংরক্ষিত ও হোম উইজেটে প্রয়োগ হয়েছে",
                )
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun copyAndCompressBackgroundImage(uri: Uri): String? {
        return try {
            val dir = File(appContext.filesDir, "bg_cache").apply { mkdirs() }
            val outFile = File(dir, "widget_custom_${System.currentTimeMillis()}.jpg")
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var sample = 1
            while (bounds.outWidth / sample > 900 || bounds.outHeight / sample > 900) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = appContext.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos)
            }
            bitmap.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    private fun defaultDimensionsForPreset(preset: WidgetSizePreset): Pair<Float, Float> = when (preset) {
        WidgetSizePreset.SMALL -> 165f to 115f
        WidgetSizePreset.MEDIUM -> 290f to 165f
        WidgetSizePreset.LARGE -> 320f to 236f
    }

    companion object {
        fun factory(app: AdaptiveDuaApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WidgetCustomizeViewModel(
                        appContext = app.applicationContext,
                        duaRepository = app.duaRepository,
                        backgroundRepository = app.backgroundRepository,
                        prefsRepository = app.prefsRepository,
                    ) as T
                }
            }
    }
}
