package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.repository.CatalogCoverageReport
import com.example.data.repository.CatalogSyncRepository
import com.example.data.repository.DuaRepository
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DuaCollectionSourceItem(
    val sourceKey: String,
    val displayName: String,
    val lastSyncedAt: Long,
    val importedCount: Int,
    val lastStatus: String,
    val isError: Boolean,
)

data class DuaCollectionUiState(
    val coverage: CatalogCoverageReport = CatalogCoverageReport(),
    val sources: List<DuaCollectionSourceItem> = emptyList(),
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
)

class DuaCollectionViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val catalogSyncRepository: CatalogSyncRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DuaCollectionUiState())
    val uiState: StateFlow<DuaCollectionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                duaRepository.allCatalogDuas,
                duaRepository.syncSources,
            ) { allDuas, syncEntities ->
                val coverage = CatalogCoverageReport.compute(allDuas)
                val byKey = syncEntities.associateBy { it.url }
                val sourceItems = CatalogSyncRepository.DEFAULT_SOURCE_KEYS_AND_NAMES.map { (key, name) ->
                    val entity: DuaSyncSourceEntity? = byKey[key]
                    val status = entity?.lastStatus.orEmpty()
                    DuaCollectionSourceItem(
                        sourceKey = key,
                        displayName = name,
                        lastSyncedAt = entity?.lastSyncedAt ?: 0L,
                        importedCount = entity?.providerTotalCount ?: entity?.importedCount ?: 0,
                        lastStatus = status.ifBlank { "এখনো সিঙ্ক করা হয়নি" },
                        isError = status.startsWith("ত্রুটি"),
                    )
                }
                coverage to sourceItems
            }.collect { (coverage, sources) ->
                _uiState.update { it.copy(coverage = coverage, sources = sources) }
            }
        }
    }

    fun syncAllNow() {
        if (_uiState.value.isSyncing) return
        _uiState.update { it.copy(isSyncing = true, statusMessage = null) }
        viewModelScope.launch {
            try {
                val summary = catalogSyncRepository.syncAllSources()
                if (summary.totalAdded > 0 || summary.totalMerged > 0) {
                    WidgetUpdater.updateAllWidgets(appContext)
                }
                val failedCount = summary.results.count { it.errorMessage != null }
                val msg = if (failedCount == 0) {
                    "সিঙ্ক সম্পন্ন: ${summary.totalAdded} নতুন, ${summary.totalMerged} মার্জ হয়েছে"
                } else {
                    "আংশিক সিঙ্ক সম্পন্ন: ${summary.totalAdded} নতুন, ${summary.totalMerged} মার্জ ($failedCount টি সোর্সে ত্রুটি)"
                }
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        coverage = summary.coverage,
                        statusMessage = msg,
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isSyncing = false,
                        statusMessage = "সিঙ্ক করতে সমস্যা হয়েছে। ইন্টারনেট সংযোগ যাচাই করুন।",
                    )
                }
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    companion object {
        fun factory(app: AdaptiveDuaApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return DuaCollectionViewModel(
                        appContext = app.applicationContext,
                        duaRepository = app.duaRepository,
                        catalogSyncRepository = app.catalogSyncRepository,
                    ) as T
                }
            }
    }
}
