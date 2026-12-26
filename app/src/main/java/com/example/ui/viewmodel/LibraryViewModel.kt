package com.example.ui.viewmodel

import android.content.Context
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.UsageEventType
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.TranslationTargetLanguage
import com.example.data.repository.AiRecommendedDuaItem
import com.example.data.repository.AiSearchOutcome
import com.example.data.repository.AiSearchRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UmmahApiRepository
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class LibraryUiState(
    val allDuas: List<DuaEntity> = emptyList(),
    val filteredDuas: List<DuaEntity> = emptyList(),
    val categories: List<String> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val favoritesOnly: Boolean = false,
    val hasMorePages: Boolean = false,
    val isTranslating: Boolean = false,
    val selectedDuaForDetail: DuaEntity? = null,
    val manualPinnedDuaId: String? = null,
    val aiSearchResults: List<AiRecommendedDuaItem> = emptyList(),
    val isAiSearching: Boolean = false,
    val aiSearchError: String? = null,
    val aiSearchFromCache: Boolean = false,
    val aiSearchExecutedForQuery: String? = null,
    val statusMessage: String? = null,
)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class LibraryViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val recommendationRepository: RecommendationRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val aiSearchRepository: AiSearchRepository? = null,
    private val ummahApiRepository: UmmahApiRepository? = null,
    initialFavoritesOnly: Boolean = false,
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow<String?>(null)
    private val favoritesOnlyFlow = MutableStateFlow(initialFavoritesOnly)
    private val pageLimitFlow = MutableStateFlow(PAGE_SIZE)

    private var aiSearchJob: Job? = null
    private val _uiState = MutableStateFlow(LibraryUiState(favoritesOnly = initialFavoritesOnly))
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            duaRepository.ensureSeededIfFirstLaunch()
        }
        val debouncedQueryFlow = queryFlow
            .debounce { if (it.isEmpty()) 0L else 250L }
            .distinctUntilChanged()

        viewModelScope.launch {
            combine(
                duaRepository.allCatalogDuas,
                debouncedQueryFlow,
                categoryFlow,
                favoritesOnlyFlow,
                pageLimitFlow,
            ) { allCatalog, query, category, favOnly, limit ->
                FilterTuple(allCatalog, query, category, favOnly, limit)
            }.combine(prefsRepository.manualPinnedDuaId) { filter, pinnedId ->
                val paged = duaRepository.getPagedCatalogDuas(
                    query = filter.query,
                    category = filter.category,
                    favoritesOnly = filter.favoritesOnly,
                    verifiedOnly = false,
                    limit = filter.limit + 1,
                    offset = 0,
                )
                val hasMore = paged.size > filter.limit
                val displayed = if (hasMore) paged.take(filter.limit) else paged
                val categories = snapAllCategories(filter.allCatalog)
                LibrarySnapshot(
                    all = filter.allCatalog,
                    displayed = displayed,
                    categories = categories,
                    hasMore = hasMore,
                    pinnedId = pinnedId,
                    appliedQuery = filter.query,
                    selectedCategory = filter.category,
                    favoritesOnly = filter.favoritesOnly,
                )
            }.flowOn(Dispatchers.IO)
                .collect { snap ->
                    _uiState.update { state ->
                        val refreshedDetail = state.selectedDuaForDetail?.let { sel ->
                            snap.all.firstOrNull { it.id == sel.id }
                        }
                        state.copy(
                            allDuas = snap.all,
                            filteredDuas = snap.displayed,
                            categories = snap.categories,
                            searchQuery = snap.appliedQuery,
                            selectedCategory = snap.selectedCategory,
                            favoritesOnly = snap.favoritesOnly,
                            hasMorePages = snap.hasMore,
                            selectedDuaForDetail = refreshedDetail,
                            manualPinnedDuaId = snap.pinnedId,
                        )
                    }
                }
        }
    }

    private fun snapAllCategories(items: List<DuaEntity>): List<String> =
        items.asSequence().map { it.category }.distinct().sorted().toList()

    fun setSearchQuery(query: String) {
        pageLimitFlow.value = PAGE_SIZE
        queryFlow.value = query
        if (query.isBlank()) {
            clearAiSearch()
        }
    }

    fun triggerAiSearch(rawQuery: String = queryFlow.value) {
        val clean = rawQuery.trim()
        if (clean.isBlank()) {
            _uiState.update { it.copy(aiSearchError = "খোঁজার জন্য কিছু লিখুন।") }
            return
        }
        val repo = aiSearchRepository ?: return
        aiSearchJob?.cancel()
        aiSearchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAiSearching = true,
                    aiSearchError = null,
                    aiSearchExecutedForQuery = clean,
                )
            }
            when (val outcome = repo.search(clean)) {
                is AiSearchOutcome.Success -> _uiState.update {
                    it.copy(
                        isAiSearching = false,
                        aiSearchResults = outcome.items,
                        aiSearchFromCache = outcome.fromCache,
                        aiSearchError = if (outcome.items.isEmpty()) "AI কোনো মানানসই যাচাইকৃত দোয়া পায়নি।" else null,
                    )
                }
                is AiSearchOutcome.Error -> _uiState.update {
                    it.copy(
                        isAiSearching = false,
                        aiSearchResults = emptyList(),
                        aiSearchError = outcome.message,
                    )
                }
            }
        }
    }

    fun clearAiSearch() {
        aiSearchJob?.cancel()
        aiSearchJob = null
        _uiState.update {
            it.copy(
                aiSearchResults = emptyList(),
                isAiSearching = false,
                aiSearchError = null,
                aiSearchFromCache = false,
                aiSearchExecutedForQuery = null,
            )
        }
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

    fun clearFilters() {
        pageLimitFlow.value = PAGE_SIZE
        queryFlow.value = ""
        categoryFlow.value = null
        favoritesOnlyFlow.value = false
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
            if (_uiState.value.manualPinnedDuaId == dua.id) {
                recommendationRepository.unpinManualDua()
                WidgetUpdater.updateAllWidgets(appContext, force = true)
                _uiState.update {
                    it.copy(
                        statusMessage = "পিন সরানো হয়েছে — অটো পরিবর্তন আবার চালু",
                    )
                }
                return@launch
            }
            if (!dua.isEffectivelyVerified) {
                _uiState.update {
                    it.copy(statusMessage = "শুধুমাত্র যাচাইকৃত দোয়া উইজেটে পিন করা যাবে")
                }
                return@launch
            }
            recommendationRepository.pinManualDua(dua)
            WidgetUpdater.updateAllWidgets(appContext, force = true)
            _uiState.update {
                it.copy(
                    statusMessage = "‘${dua.titleBn}’ হোম ও উইজেটে পিন করা হয়েছে",
                )
            }
        }
    }

    fun restoreDefaultVerifiedDuas() {
        viewModelScope.launch {
            duaRepository.restoreVerifiedSeedDuas()
            recommendationRepository.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(statusMessage = "মূল দোয়া সংগ্রহ লোড করা হয়েছে") }
        }
    }

    fun translateSelectedDuaWithAi(dua: DuaEntity, targetLanguage: TranslationTargetLanguage) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTranslating = true) }
            val (updated, notice) = recommendationRepository.translateDuaOnDemand(dua, targetLanguage)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    isTranslating = false,
                    selectedDuaForDetail = if (it.selectedDuaForDetail?.id == updated.id) updated else it.selectedDuaForDetail,
                    statusMessage = notice,
                )
            }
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
        val limit: Int,
    )

    private data class LibrarySnapshot(
        val all: List<DuaEntity>,
        val displayed: List<DuaEntity>,
        val categories: List<String>,
        val hasMore: Boolean,
        val pinnedId: String?,
        val appliedQuery: String,
        val selectedCategory: String?,
        val favoritesOnly: Boolean,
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
                    aiSearchRepository = app.aiSearchRepository,
                    ummahApiRepository = app.ummahApiRepository,
                    initialFavoritesOnly = initialFavoritesOnly,
                ) as T
            }
        }
    }
}
