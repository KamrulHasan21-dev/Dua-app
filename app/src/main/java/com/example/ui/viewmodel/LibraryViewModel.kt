package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LibraryUiState(
    val allDuas: List<DuaEntity> = emptyList(),
    val filteredDuas: List<DuaEntity> = emptyList(),
    val categories: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val favoritesOnly: Boolean = false,
    val selectedDuaForDetail: DuaEntity? = null,
    val manualPinnedDuaId: String? = null,
    val statusMessage: String? = null,
)

class LibraryViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val recommendationRepository: RecommendationRepository,
    private val prefsRepository: UserPreferencesRepository,
    initialFavoritesOnly: Boolean = false,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow<String?>(null)
    private val favoritesOnlyFlow = MutableStateFlow(initialFavoritesOnly)

    private val _uiState = MutableStateFlow(LibraryUiState(favoritesOnly = initialFavoritesOnly))
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            duaRepository.ensureSeededIfFirstLaunch()
        }
        viewModelScope.launch {
            combine(
                duaRepository.verifiedDuas,
                queryFlow,
                categoryFlow,
                favoritesOnlyFlow,
                prefsRepository.manualPinnedDuaId,
            ) { duas, query, category, favOnly, pinnedId ->
                val filtered = duas.filter { dua ->
                    val matchesFav = !favOnly || dua.isFavorite
                    val matchesCat = category == null || dua.category == category
                    val q = query.trim().lowercase()
                    val matchesQuery = q.isEmpty() ||
                        dua.titleBn.lowercase().contains(q) ||
                        dua.titleEn.lowercase().contains(q) ||
                        dua.arabicText.contains(q) ||
                        dua.bengaliPronunciation.lowercase().contains(q) ||
                        dua.bengaliMeaning.lowercase().contains(q) ||
                        dua.englishTranslation.lowercase().contains(q) ||
                        dua.sourceReference.lowercase().contains(q)
                    matchesFav && matchesCat && matchesQuery
                }
                Triple(duas, filtered, pinnedId)
            }.collect { (all, filtered, pinnedId) ->
                _uiState.update { state ->
                    val refreshedDetail = state.selectedDuaForDetail?.let { sel ->
                        all.firstOrNull { it.id == sel.id }
                    }
                    state.copy(
                        allDuas = all,
                        filteredDuas = filtered,
                        categories = all.map { it.category }.distinct().sorted(),
                        searchQuery = queryFlow.value,
                        selectedCategory = categoryFlow.value,
                        favoritesOnly = favoritesOnlyFlow.value,
                        selectedDuaForDetail = refreshedDetail,
                        manualPinnedDuaId = pinnedId,
                    )
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        queryFlow.value = query
    }

    fun selectCategory(category: String?) {
        categoryFlow.value = category
    }

    fun setFavoritesOnly(only: Boolean) {
        favoritesOnlyFlow.value = only
    }

    fun openDuaDetail(dua: DuaEntity) {
        _uiState.update { it.copy(selectedDuaForDetail = dua) }
    }

    fun closeDuaDetail() {
        _uiState.update { it.copy(selectedDuaForDetail = null) }
    }

    fun toggleFavorite(dua: DuaEntity) {
        viewModelScope.launch {
            duaRepository.toggleFavorite(dua)
            WidgetUpdater.updateAllWidgets(appContext)
        }
    }

    fun pinDuaToHomeAndWidget(dua: DuaEntity) {
        viewModelScope.launch {
            recommendationRepository.pinManualDua(dua)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    statusMessage = "‘${dua.titleBn}’ হোম ও উইজেটে ম্যানুয়ালি সেট করা হয়েছে",
                )
            }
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
                report.rejectedCount > 0 -> "${report.imported.size}টি যাচাইকৃত দোয়া যোগ হয়েছে (${report.rejectedCount}টি অযাচাইকৃত বাতিল)"
                else -> "${report.imported.size}টি যাচাইকৃত দোয়া সফলভাবে যোগ হয়েছে"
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

    fun clearAllLibraryData() {
        viewModelScope.launch {
            duaRepository.clearAllDuas()
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(statusMessage = "দোয়া লাইব্রেরি খালি করা হয়েছে") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    companion object {
        fun factory(
            app: AdaptiveDuaApplication,
            initialFavoritesOnly: Boolean = false,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return LibraryViewModel(
                    appContext = app.applicationContext,
                    duaRepository = app.duaRepository,
                    recommendationRepository = app.recommendationRepository,
                    prefsRepository = app.prefsRepository,
                    initialFavoritesOnly = initialFavoritesOnly,
                ) as T
            }
        }
    }
}
