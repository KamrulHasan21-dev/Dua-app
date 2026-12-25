package com.example.ui.viewmodel

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.DuaEntity
import com.example.data.repository.CollectionRepository
import com.example.data.repository.CollectionWithCount
import com.example.data.repository.DuaRepository
import com.example.widget.WidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class MyCollectionUiState(
    val favoriteDuas: List<DuaEntity> = emptyList(),
    val allDuas: List<DuaEntity> = emptyList(),
    val collections: List<CollectionWithCount> = emptyList(),
    val selectedCollectionId: String? = null,
    val statusMessage: String? = null,
) {
    val selectedCollection: CollectionWithCount?
        get() = collections.firstOrNull { it.collection.id == selectedCollectionId }
}

class MyCollectionViewModel(
    private val appContext: Context,
    private val duaRepository: DuaRepository,
    private val collectionRepository: CollectionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MyCollectionUiState())
    val uiState: StateFlow<MyCollectionUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                duaRepository.favoriteDuas,
                duaRepository.allCatalogDuas,
                collectionRepository.collectionsWithCounts,
            ) { favs, all, cols ->
                Triple(favs, all, cols)
            }.collect { (favs, all, cols) ->
                _uiState.update { state ->
                    val validSelected = state.selectedCollectionId?.takeIf { id ->
                        cols.any { it.collection.id == id }
                    }
                    state.copy(
                        favoriteDuas = favs,
                        allDuas = all,
                        collections = cols,
                        selectedCollectionId = validSelected,
                    )
                }
            }
        }
    }

    fun selectCollection(collectionId: String?) {
        _uiState.update { it.copy(selectedCollectionId = collectionId) }
    }

    fun removeFavorite(dua: DuaEntity) {
        viewModelScope.launch {
            duaRepository.toggleFavorite(dua)
            WidgetUpdater.updateAllWidgets(appContext)
            _uiState.update { it.copy(statusMessage = "প্রিয় তালিকা থেকে সরানো হয়েছে") }
        }
    }

    fun createCollection(name: String) {
        viewModelScope.launch {
            val created = collectionRepository.createCollection(name)
            if (created != null) {
                _uiState.update { it.copy(statusMessage = "‘${created.name}’ সংগ্রহ তৈরি হয়েছে") }
            }
        }
    }

    fun renameCollection(id: String, newName: String) {
        viewModelScope.launch {
            if (collectionRepository.renameCollection(id, newName)) {
                _uiState.update { it.copy(statusMessage = "সংগ্রহের নাম পরিবর্তন হয়েছে") }
            }
        }
    }

    fun deleteCollection(id: String) {
        viewModelScope.launch {
            collectionRepository.deleteCollection(id)
            _uiState.update {
                it.copy(
                    selectedCollectionId = if (it.selectedCollectionId == id) null else it.selectedCollectionId,
                    statusMessage = "সংগ্রহ মুছে ফেলা হয়েছে",
                )
            }
        }
    }

    fun addDuaToCollection(collectionId: String, duaId: String) {
        viewModelScope.launch {
            collectionRepository.addDuaToCollection(collectionId, duaId)
            _uiState.update { it.copy(statusMessage = "দোয়া সংগ্রহে যুক্ত হয়েছে") }
        }
    }

    fun removeDuaFromCollection(collectionId: String, duaId: String) {
        viewModelScope.launch {
            collectionRepository.removeDuaFromCollection(collectionId, duaId)
            _uiState.update { it.copy(statusMessage = "সংগ্রহ থেকে সরানো হয়েছে") }
        }
    }

    fun moveDuaToCollection(duaId: String, fromCollectionId: String?, toCollectionId: String) {
        viewModelScope.launch {
            collectionRepository.moveDuaToCollection(duaId, fromCollectionId, toCollectionId)
            _uiState.update { it.copy(statusMessage = "দোয়া সংগ্রহে সরানো হয়েছে") }
        }
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    companion object {
        fun factory(app: AdaptiveDuaApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return MyCollectionViewModel(
                        appContext = app.applicationContext,
                        duaRepository = app.duaRepository,
                        collectionRepository = app.collectionRepository,
                    ) as T
                }
            }
    }
}
