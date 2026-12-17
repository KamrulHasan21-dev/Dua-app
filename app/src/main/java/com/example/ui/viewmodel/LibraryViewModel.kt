package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.local.db.UsageEventType
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.OnlineSyncResult
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UserDuaAddResult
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
    val syncSources: List<DuaSyncSourceEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val favoritesOnly: Boolean = false,
    val verifiedOnlyFilter: Boolean = false,
    val hasMorePages: Boolean = false,
    val isSyncingOnline: Boolean = false,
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
    private val verifiedOnlyFlow = MutableStateFlow(false)
    private val pageLimitFlow = MutableStateFlow(PAGE_SIZE)

    private val _uiState = MutableStateFlow(LibraryUiState(favoritesOnly = initialFavoritesOnly))
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            duaRepository.ensureSeededIfFirstLaunch()
        }
        viewModelScope.launch {
            combine(
                duaRepository.allCatalogDuas,
                queryFlow,
                categoryFlow,
                favoritesOnlyFlow,
                verifiedOnlyFlow,
            ) { allCatalog, query, category, favOnly, verifiedOnly ->
                FilterTuple(allCatalog, query, category, favOnly, verifiedOnly)
            }.combine(pageLimitFlow) { filter, limit ->
                filter to limit
            }.combine(prefsRepository.manualPinnedDuaId) { (filter, limit), pinnedId ->
                Triple(filter, limit, pinnedId)
            }.combine(duaRepository.syncSources) { (filter, limit, pinnedId), syncSources ->
                val paged = duaRepository.getPagedCatalogDuas(
                    query = filter.query,
                    category = filter.category,
                    favoritesOnly = filter.favoritesOnly,
                    verifiedOnly = filter.verifiedOnly,
                    limit = limit + 1,
                    offset = 0,
                )
                val hasMore = paged.size > limit
                val displayed = if (hasMore) paged.take(limit) else paged
                LibrarySnapshot(
                    all = filter.allCatalog,
                    displayed = displayed,
                    hasMore = hasMore,
                    pinnedId = pinnedId,
                    syncSources = syncSources,
                )
            }.collect { snap ->
                _uiState.update { state ->
                    val refreshedDetail = state.selectedDuaForDetail?.let { sel ->
                        snap.all.firstOrNull { it.id == sel.id }
                    }
                    state.copy(
                        allDuas = snap.all,
                        filteredDuas = snap.displayed,
                        categories = snap.all.map { it.category }.distinct().sorted(),
                        syncSources = snap.syncSources,
                        searchQuery = queryFlow.value,
                        selectedCategory = categoryFlow.value,
                        favoritesOnly = favoritesOnlyFlow.value,
                        verifiedOnlyFilter = verifiedOnlyFlow.value,
                        hasMorePages = snap.hasMore,
                        selectedDuaForDetail = refreshedDetail,
                        manualPinnedDuaId = snap.pinnedId,
                    )
                }
            }
        }
    }

    fun setSearchQuery(query: String) {
        pageLimitFlow.value = PAGE_SIZE
        queryFlow.value = query
    }

    fun selectCategory(category: String?) {
        pageLimitFlow.value = PAGE_SIZE
        categoryFlow.value = category
        if (!category.isNullOrBlank()) {
            viewModelScope.launch {
                duaRepository.logUsageEvent(
                    eventType = UsageEventType.FILTER_CATEGORY,
                    category = category,
                )
            }
        }
    }

    fun setFavoritesOnly(only: Boolean) {
        pageLimitFlow.value = PAGE_SIZE
        favoritesOnlyFlow.value = only
    }

    fun setVerifiedOnlyFilter(only: Boolean) {
        pageLimitFlow.value = PAGE_SIZE
        verifiedOnlyFlow.value = only
    }

    fun loadNextPage() {
        if (_uiState.value.hasMorePages) {
            pageLimitFlow.value += PAGE_SIZE
        }
    }

    fun openDuaDetail(dua: DuaEntity) {
        _uiState.update { it.copy(selectedDuaForDetail = dua) }
        viewModelScope.launch {
            duaRepository.logUsageEvent(
                eventType = UsageEventType.VIEW_DUA_DETAIL,
                duaId = dua.id,
                category = dua.category,
            )
        }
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
            if (!dua.isEffectivelyVerified) {
                _uiState.update {
                    it.copy(statusMessage = "শুধুমাত্র যাচাইকৃত (Verified) দোয়া উইজেটে পিন করা যাবে")
                }
                return@launch
            }
            recommendationRepository.pinManualDua(dua)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    statusMessage = "‘${dua.titleBn}’ হোম ও উইজেটে ম্যানুয়ালি সেট করা হয়েছে",
                )
            }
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
                is UserDuaAddResult.Added -> "ব্যক্তিগত দোয়া যুক্ত হয়েছে (অযাচাইকৃত হিসেবে আলাদা রাখা হয়েছে)"
                is UserDuaAddResult.Duplicate -> res.reason
                is UserDuaAddResult.Invalid -> res.reason
            }
            _uiState.update { it.copy(statusMessage = msg) }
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

    private data class FilterTuple(
        val allCatalog: List<DuaEntity>,
        val query: String,
        val category: String?,
        val favoritesOnly: Boolean,
        val verifiedOnly: Boolean,
    )

    private data class LibrarySnapshot(
        val all: List<DuaEntity>,
        val displayed: List<DuaEntity>,
        val hasMore: Boolean,
        val pinnedId: String?,
        val syncSources: List<DuaSyncSourceEntity>,
    )

    companion object {
        private const val PAGE_SIZE = 30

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
