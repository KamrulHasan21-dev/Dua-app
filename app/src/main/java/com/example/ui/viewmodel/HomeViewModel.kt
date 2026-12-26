package com.example.ui.viewmodel

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.UsageEventType
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.WidgetConfig
import com.example.data.remote.TranslationTargetLanguage
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.TimeSceneRepository
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.TimeSceneState
import com.example.domain.recommendation.LocalTimeSceneEngine
import com.example.widget.WidgetPinHelper
import com.example.widget.WidgetPinOutcome
import com.example.widget.WidgetSizePreset
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isTranslating: Boolean = false,
    val currentDua: DuaEntity? = null,
    val latestReaction: String? = null,
    val reason: String = "",
    val source: String = "LOCAL",
    val timeSlot: ContextTimeSlot = ContextTimeSlot.current(),
    val timeScene: TimeSceneState = LocalTimeSceneEngine().buildLocalScene(emptyList()),
    val isTimeSceneLoading: Boolean = false,
    val widgetConfig: WidgetConfig = WidgetConfig(),
    val showManualPinInstructions: Boolean = false,
    val feedbackBanner: String? = null,
    val activeCardPage: Int = 0,
    val deepLinkedDua: DuaEntity? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val recommendationRepository: RecommendationRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val timeSceneRepository: TimeSceneRepository? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        observeState()
        loadInitialRecommendation()
        loadTimeScene(forceRefresh = false)
    }

    private fun observeState() {
        viewModelScope.launch {
            combine(
                duaRepository.verifiedDuas,
                prefsRepository.activeDuaId,
                prefsRepository.activeReason,
                prefsRepository.activeSource,
                prefsRepository.widgetConfig,
            ) { duas, activeId, reason, source, config ->
                val matched = duas.firstOrNull { it.id == activeId } ?: duas.firstOrNull()
                Triple(matched, reason to source, config)
            }.collect { (dua, meta, config) ->
                _uiState.update { state ->
                    state.copy(
                        isLoading = false,
                        currentDua = dua,
                        reason = meta.first,
                        source = meta.second,
                        timeSlot = ContextTimeSlot.current(),
                        widgetConfig = config,
                    )
                }
            }
        }

        viewModelScope.launch {
            _uiState
                .map { it.currentDua?.id }
                .distinctUntilChanged()
                .flatMapLatest { duaId ->
                    if (duaId.isNullOrBlank()) flowOf(null)
                    else duaRepository.observeLatestReactionForDua(duaId)
                }
                .collect { reaction ->
                    _uiState.update { it.copy(latestReaction = reaction) }
                }
        }
    }

    fun loadInitialRecommendation() {
        viewModelScope.launch {
            recommendationRepository.getOrComputeCurrentDua(
                forceRefresh = false,
                allowAiCall = false,
            )
        }
    }

    fun loadTimeScene(forceRefresh: Boolean = false) {
        val repo = timeSceneRepository ?: return
        viewModelScope.launch {
            if (!forceRefresh) {
                val immediateLocal = repo.applyImmediateLocalSceneDua(
                    appContext = appContext,
                    allowWidgetUpdate = false,
                )
                _uiState.update { it.copy(timeScene = immediateLocal, timeSlot = immediateLocal.scene, isTimeSceneLoading = true) }
            } else {
                _uiState.update { it.copy(isTimeSceneLoading = true) }
            }
            val resolved = repo.resolveAndApplyTimeScene(
                appContext = appContext,
                forceRefresh = forceRefresh,
                allowWidgetUpdate = true,
            )
            val notice = if (forceRefresh) resolved.fallbackNoteBn else null
            _uiState.update {
                it.copy(
                    timeScene = resolved,
                    timeSlot = resolved.scene,
                    isTimeSceneLoading = false,
                    feedbackBanner = notice ?: it.feedbackBanner,
                )
            }
        }
    }

    fun refreshRecommendation(allowAi: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true) }
            val current = _uiState.value.currentDua
            duaRepository.logUsageEvent(
                eventType = UsageEventType.MANUAL_REFRESH,
                duaId = current?.id,
                category = current?.category.orEmpty(),
            )
            val result = recommendationRepository.getOrComputeCurrentDua(
                forceRefresh = true,
                allowAiCall = allowAi,
            )
            WidgetUpdater.updateAllWidgets(appContext)
            val banner = if (result == null) "কোনো যাচাইকৃত দোয়া পাওয়া যায়নি" else null
            _uiState.update {
                it.copy(
                    isRefreshing = false,
                    currentDua = result?.dua ?: it.currentDua,
                    reason = result?.reason ?: it.reason,
                    source = result?.source ?: it.source,
                    timeSlot = ContextTimeSlot.current(),
                    feedbackBanner = banner,
                )
            }
        }
    }

    fun translateCurrentDuaWithAi(targetLanguage: TranslationTargetLanguage) {
        val dua = _uiState.value.currentDua ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isTranslating = true) }
            val (updated, notice) = recommendationRepository.translateDuaOnDemand(dua, targetLanguage)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    isTranslating = false,
                    currentDua = updated,
                    feedbackBanner = notice,
                )
            }
        }
    }

    fun onDuaDetailOpened(dua: DuaEntity) {
        viewModelScope.launch {
            duaRepository.logUsageEvent(
                eventType = UsageEventType.VIEW_DUA_DETAIL,
                duaId = dua.id,
                category = dua.category,
            )
        }
    }

    fun openDuaById(duaId: String) {
        if (duaId.isBlank()) return
        viewModelScope.launch {
            val found = duaRepository.getAnyDuaById(duaId) ?: _uiState.value.currentDua
            if (found != null) {
                duaRepository.logUsageEvent(
                    eventType = UsageEventType.VIEW_DUA_DETAIL,
                    duaId = found.id,
                    category = found.category,
                )
                _uiState.update { it.copy(deepLinkedDua = found) }
            }
        }
    }

    fun consumeDeepLinkedDua() {
        _uiState.update { it.copy(deepLinkedDua = null) }
    }

    fun setActiveCardPage(page: Int) {
        _uiState.update { it.copy(activeCardPage = page.coerceIn(0, 2)) }
    }

    fun likeCurrentDua() {
        val dua = _uiState.value.currentDua ?: return
        viewModelScope.launch {
            duaRepository.recordLike(dua, ContextTimeSlot.current().key)
            prefsRepository.bumpWidgetRevision()
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    latestReaction = FeedbackActionType.LIKE,
                    feedbackBanner = "পছন্দ সংরক্ষিত হয়েছে — ভবিষ্যৎ সুপারিশে অগ্রাধিকার পাবে",
                )
            }
        }
    }

    fun dislikeCurrentDua() {
        val dua = _uiState.value.currentDua ?: return
        viewModelScope.launch {
            duaRepository.recordDislike(dua, ContextTimeSlot.current().key)
            val next = recommendationRepository.getOrComputeCurrentDua(forceRefresh = true, allowAiCall = false)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    currentDua = next?.dua ?: it.currentDua,
                    reason = next?.reason ?: it.reason,
                    feedbackBanner = "মতামত সংরক্ষিত হয়েছে ও নতুন দোয়া দেখানো হচ্ছে",
                )
            }
        }
    }

    fun toggleFavoriteCurrentDua() {
        val dua = _uiState.value.currentDua ?: return
        toggleFavoriteDua(dua)
    }

    fun toggleFavoriteDua(dua: DuaEntity) {
        viewModelScope.launch {
            val isNowFav = duaRepository.toggleFavorite(dua)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update {
                it.copy(
                    feedbackBanner = if (isNowFav) "পছন্দের তালিকায় যোগ করা হয়েছে" else "পছন্দের তালিকা থেকে সরানো হয়েছে",
                )
            }
        }
    }

    fun requestAddWidgetToHomeScreen(sizePreset: WidgetSizePreset = WidgetSizePreset.MEDIUM_4X2) {
        when (WidgetPinHelper.requestPinWidget(appContext, sizePreset)) {
            WidgetPinOutcome.Requested -> {
                _uiState.update { it.copy(feedbackBanner = "হোম স্ক্রিনে উইজেট যোগ করার অনুরোধ পাঠানো হয়েছে") }
            }
            WidgetPinOutcome.UnsupportedLauncher -> {
                _uiState.update { it.copy(showManualPinInstructions = true) }
            }
        }
    }

    fun dismissManualPinDialog() {
        _uiState.update { it.copy(showManualPinInstructions = false) }
    }

    fun clearFeedbackBanner() {
        _uiState.update { it.copy(feedbackBanner = null) }
    }

    companion object {
        fun factory(app: AdaptiveDuaApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return HomeViewModel(
                        appContext = app.applicationContext,
                        duaRepository = app.duaRepository,
                        recommendationRepository = app.recommendationRepository,
                        prefsRepository = app.prefsRepository,
                        timeSceneRepository = app.timeSceneRepository,
                    ) as T
                }
            }
    }
}
