package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.QuranLastRead
import com.example.data.local.prefs.QuranReaderSettings
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.VoiceSettings
import com.example.data.repository.QuranRepository
import com.example.worker.QuranDownloadWorker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class QuranListUiState(
    val allSurahs: List<QuranSurahEntity> = emptyList(),
    val filteredSurahs: List<QuranSurahEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedJuz: Int? = null,
    val lastRead: QuranLastRead = QuranLastRead(),
    val downloadedCount: Int = 0,
    val isFullDownloading: Boolean = false,
    val fullDownloadCompleted: Int = 0,
    val fullDownloadTotal: Int = QuranRepository.TOTAL_SURAHS,
    val bookmarkedCount: Int = 0,
    val bookmarkedAyahs: List<QuranAyahEntity> = emptyList(),
    val statusMessage: String? = null,
)

data class QuranReaderUiState(
    val surah: QuranSurahEntity? = null,
    val ayahs: List<QuranAyahEntity> = emptyList(),
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val readerSettings: QuranReaderSettings = QuranReaderSettings(),
    val voiceSettings: VoiceSettings = VoiceSettings(),
    val isDownloadingAudio: Boolean = false,
    val audioDownloadDone: Int = 0,
    val audioDownloadTotal: Int = 0,
    val isCloudVoiceConfigured: Boolean = false,
    val isDownloadingBnAudio: Boolean = false,
    val bnAudioDownloadDone: Int = 0,
    val bnAudioDownloadTotal: Int = 0,
    val bengaliAttribution: String = "",
    val statusMessage: String? = null,
)

class QuranViewModel(
    private val appContext: Context,
    private val quranRepository: QuranRepository,
    private val prefsRepository: UserPreferencesRepository,
) : ViewModel() {

    private val _listState = MutableStateFlow(QuranListUiState())
    val listState: StateFlow<QuranListUiState> = _listState.asStateFlow()

    private val _readerState = MutableStateFlow(QuranReaderUiState())
    val readerState: StateFlow<QuranReaderUiState> = _readerState.asStateFlow()

    private var activeObservedSurahJob: kotlinx.coroutines.Job? = null
    private var activeSurahNumber: Int = 0

    init {
        viewModelScope.launch {
            quranRepository.ensureSurahsSeeded()
        }
        viewModelScope.launch {
            combine(
                quranRepository.allSurahs,
                quranRepository.downloadedSurahCount,
                quranRepository.lastRead,
                quranRepository.bookmarkedAyahs,
            ) { surahs, dlCount, lastRead, bookmarks ->
                Quad(surahs, dlCount, lastRead, bookmarks)
            }.collect { (surahs, dlCount, lastRead, bookmarks) ->
                _listState.update { state ->
                    val filtered = QuranRepository.filterSurahs(
                        surahs = surahs,
                        query = state.searchQuery,
                        juzFilter = state.selectedJuz,
                    )
                    state.copy(
                        allSurahs = surahs,
                        filteredSurahs = filtered,
                        downloadedCount = dlCount,
                        lastRead = lastRead,
                        bookmarkedCount = bookmarks.size,
                        bookmarkedAyahs = bookmarks,
                    )
                }
            }
        }
        viewModelScope.launch {
            combine(
                prefsRepository.quranReaderSettings,
                prefsRepository.voiceSettings,
                prefsRepository.bengaliCloudVoiceSettings,
            ) { reader, voice, cloud -> Triple(reader, voice, cloud) }
                .collect { (reader, voice, cloud) ->
                    _readerState.update {
                        it.copy(
                            readerSettings = reader,
                            voiceSettings = voice,
                            isCloudVoiceConfigured = cloud.isConfigured,
                        )
                    }
                }
        }
        observeFullDownloadWork()
    }

    private fun observeFullDownloadWork() {
        val isRobolectric = android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
        if (isRobolectric) return
        viewModelScope.launch {
            runCatching {
                WorkManager.getInstance(appContext)
                    .getWorkInfosForUniqueWorkFlow(QuranDownloadWorker.UNIQUE_WORK_NAME)
                    .collect { infos ->
                        val info = infos.firstOrNull() ?: return@collect
                        val running = info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED
                        val done = info.progress.getInt(QuranDownloadWorker.KEY_COMPLETED, _listState.value.downloadedCount)
                        val total = info.progress.getInt(QuranDownloadWorker.KEY_TOTAL, QuranRepository.TOTAL_SURAHS)
                        val err = info.outputData.getString(QuranDownloadWorker.KEY_ERROR)
                        _listState.update {
                            it.copy(
                                isFullDownloading = running,
                                fullDownloadCompleted = done,
                                fullDownloadTotal = total,
                                statusMessage = if (info.state == WorkInfo.State.FAILED && err != null) err else it.statusMessage,
                            )
                        }
                    }
            }
        }
    }

    fun setSearchQuery(query: String) {
        _listState.update { state ->
            state.copy(
                searchQuery = query,
                filteredSurahs = QuranRepository.filterSurahs(
                    surahs = state.allSurahs,
                    query = query,
                    juzFilter = state.selectedJuz,
                ),
            )
        }
    }

    fun selectJuzFilter(juz: Int?) {
        _listState.update { state ->
            val next = if (state.selectedJuz == juz) null else juz
            state.copy(
                selectedJuz = next,
                filteredSurahs = QuranRepository.filterSurahs(
                    surahs = state.allSurahs,
                    query = state.searchQuery,
                    juzFilter = next,
                ),
            )
        }
    }

    fun startFullQuranDownload() {
        QuranDownloadWorker.enqueue(appContext)
        _listState.update {
            it.copy(
                isFullDownloading = true,
                statusMessage = "সম্পূর্ণ কুরআন (আরবি + বাংলা) ডাউনলোড শুরু হয়েছে",
            )
        }
    }

    fun cancelFullQuranDownload() {
        QuranDownloadWorker.cancel(appContext)
        _listState.update { it.copy(isFullDownloading = false, statusMessage = "ডাউনলোড বিরতি দেওয়া হয়েছে") }
    }

    suspend fun findJuzStartLocation(juz: Int): Pair<Int, Int> =
        quranRepository.findStartLocationForJuz(juz)

    fun openSurah(surahNumber: Int, forceRefresh: Boolean = false) {
        if (surahNumber !in 1..114) return
        if (activeSurahNumber != surahNumber) {
            activeObservedSurahJob?.cancel()
            activeSurahNumber = surahNumber
            activeObservedSurahJob = viewModelScope.launch {
                combine(
                    quranRepository.observeSurah(surahNumber),
                    quranRepository.observeAyahsForSurah(surahNumber),
                ) { surah, ayahs -> surah to ayahs }
                    .collect { (surah, ayahs) ->
                        _readerState.update { it.copy(surah = surah, ayahs = ayahs) }
                    }
            }
        }
        viewModelScope.launch {
            _readerState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val chosenEdition = _readerState.value.voiceSettings.bengaliTranslatorId
                quranRepository.ensureSurahLoaded(
                    surahNumber = surahNumber,
                    forceRefresh = forceRefresh,
                    preferredBengaliEditionId = chosenEdition,
                )
                val attr = quranRepository.loadTranslatorAttributionFromDb(surahNumber)
                _readerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = null,
                        bengaliAttribution = attr,
                    )
                }
            } catch (e: Exception) {
                _readerState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = if (it.ayahs.isEmpty()) {
                            e.message ?: "সূরা ডাউনলোড করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করুন।"
                        } else null,
                    )
                }
            }
        }
    }

    fun toggleBookmark(surahNumber: Int, ayahNumber: Int) {
        viewModelScope.launch {
            val saved = quranRepository.toggleBookmark(surahNumber, ayahNumber)
            _readerState.update {
                it.copy(statusMessage = if (saved) "আয়াত বুকমার্ক করা হয়েছে" else "বুকমার্ক সরানো হয়েছে")
            }
        }
    }

    fun saveLastRead(surahNumber: Int, ayahNumber: Int) {
        val nameBn = _readerState.value.surah?.bengaliName
            ?: _listState.value.allSurahs.firstOrNull { it.number == surahNumber }?.bengaliName.orEmpty()
        viewModelScope.launch {
            quranRepository.saveLastRead(surahNumber, ayahNumber, nameBn)
        }
    }

    fun updateReaderSettings(transform: (QuranReaderSettings) -> QuranReaderSettings) {
        val next = transform(_readerState.value.readerSettings)
        _readerState.update { it.copy(readerSettings = next) }
        viewModelScope.launch {
            prefsRepository.saveQuranReaderSettings(next)
        }
    }

    fun selectReciter(editionId: String) {
        val next = _readerState.value.voiceSettings.copy(reciterId = editionId, quranReciter = editionId)
        _readerState.update { it.copy(voiceSettings = next) }
        viewModelScope.launch {
            prefsRepository.saveVoiceSettings(next)
            val app = appContext as? AdaptiveDuaApplication
            app?.playbackManager?.reloadSettings(reciterChanged = true)
        }
    }

    fun selectBengaliTranslator(translatorId: String) {
        val next = _readerState.value.voiceSettings.copy(bengaliTranslatorId = translatorId)
        _readerState.update { it.copy(voiceSettings = next) }
        viewModelScope.launch {
            prefsRepository.saveVoiceSettings(next)
            if (activeSurahNumber in 1..114) {
                runCatching {
                    quranRepository.refreshBengaliTextForSurah(activeSurahNumber, translatorId)
                }
                val attr = quranRepository.getTranslatorAttribution(activeSurahNumber)
                _readerState.update { it.copy(bengaliAttribution = attr) }
            }
            val app = appContext as? AdaptiveDuaApplication
            app?.playbackManager?.reloadSettings(reciterChanged = false)
        }
    }

    fun downloadCurrentSurahAudioOffline() {
        val surah = _readerState.value.surah ?: return
        if (_readerState.value.isDownloadingAudio) return
        val reciterId = _readerState.value.voiceSettings.reciterId
        viewModelScope.launch {
            _readerState.update {
                it.copy(
                    isDownloadingAudio = true,
                    audioDownloadDone = 0,
                    audioDownloadTotal = surah.ayahCount,
                )
            }
            val ok = quranRepository.downloadSurahAudioOffline(
                surahNumber = surah.number,
                reciterId = reciterId,
                onProgress = { done, total ->
                    _readerState.update {
                        it.copy(audioDownloadDone = done, audioDownloadTotal = total)
                    }
                },
            )
            _readerState.update {
                it.copy(
                    isDownloadingAudio = false,
                    statusMessage = if (ok) "সূরার অডিও অফলাইনে সংরক্ষিত হয়েছে" else "অডিও ডাউনলোড আংশিক/ব্যর্থ হয়েছে",
                )
            }
        }
    }

    fun downloadCurrentSurahBengaliAudio() {
        val app = appContext as? AdaptiveDuaApplication ?: return
        val surah = _readerState.value.surah ?: return
        val ayahs = _readerState.value.ayahs
        if (ayahs.isEmpty() || _readerState.value.isDownloadingBnAudio) return
        if (!_readerState.value.isCloudVoiceConfigured) {
            _readerState.update {
                it.copy(statusMessage = "সেটিংসে ক্লাউড বাংলা ভয়েস কী ও রিজিয়ন দিন")
            }
            return
        }
        val speed = _readerState.value.voiceSettings.bengaliVoiceSpeed
        viewModelScope.launch {
            _readerState.update {
                it.copy(
                    isDownloadingBnAudio = true,
                    bnAudioDownloadDone = 0,
                    bnAudioDownloadTotal = ayahs.size,
                )
            }
            var successCount = 0
            for ((index, ayah) in ayahs.withIndex()) {
                val res = app.azureCloudBengaliVoiceProvider.audioFor(
                    surah = surah.number,
                    ayah = ayah.ayahNumber,
                    text = ayah.bengaliText,
                    speed = speed,
                )
                if (res != null && res.hasPlayableAudio) {
                    successCount++
                }
                _readerState.update {
                    it.copy(bnAudioDownloadDone = index + 1)
                }
            }
            _readerState.update {
                it.copy(
                    isDownloadingBnAudio = false,
                    statusMessage = when {
                        successCount == ayahs.size -> "এই সূরার বাংলা অডিও ডাউনলোড হয়েছে"
                        successCount > 0 -> "বাংলা অডিও আংশিক সংরক্ষিত ($successCount/${ayahs.size})"
                        else -> app.azureCloudBengaliVoiceProvider.getLastFailureReason()
                            .ifBlank { "বাংলা অডিও ডাউনলোড ব্যর্থ হয়েছে" }
                    },
                )
            }
        }
    }

    fun clearListStatus() {
        _listState.update { it.copy(statusMessage = null) }
    }

    fun clearReaderStatus() {
        _readerState.update { it.copy(statusMessage = null) }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    companion object {
        fun factory(app: AdaptiveDuaApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return QuranViewModel(
                        appContext = app.applicationContext,
                        quranRepository = app.quranRepository,
                        prefsRepository = app.prefsRepository,
                    ) as T
                }
            }
    }
}
