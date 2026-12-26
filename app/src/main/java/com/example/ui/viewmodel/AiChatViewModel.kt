package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AdaptiveDuaApplication
import com.example.data.local.db.AgentActionLogEntity
import com.example.data.local.db.AiChatMessageEntity
import com.example.data.local.db.UserMemoryEntity
import com.example.data.local.db.UserMemorySource
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiChatAgentResponse
import com.example.data.remote.AiChatHistoryMessage
import com.example.data.remote.AiWebSource
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.example.data.repository.AiChatRepository
import com.example.data.repository.AiMemoryRepository
import com.example.data.repository.DuaRepository
import com.example.domain.agent.AgentExecutionOutcome
import com.example.domain.agent.AppliedAgentChip
import com.example.domain.agent.SettingsAgentExecutor
import com.example.domain.recommendation.AiCatalogIndexBuilder
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@JsonClass(generateAdapter = true)
internal data class ChatMetadataEnvelope(
    @Json(name = "chips") val chips: List<AppliedAgentChip> = emptyList(),
    @Json(name = "sources") val sources: List<AiWebSource> = emptyList(),
    @Json(name = "usedWebSearch") val usedWebSearch: Boolean = false,
)

data class ChatMessageUiItem(
    val id: Long,
    val role: String,
    val content: String,
    val chips: List<AppliedAgentChip>,
    val createdAt: Long,
    val webSources: List<AiWebSource> = emptyList(),
    val usedWebSearch: Boolean = false,
)

data class AiChatUiState(
    val messages: List<ChatMessageUiItem> = emptyList(),
    val memories: List<UserMemoryEntity> = emptyList(),
    val actionLogs: List<AgentActionLogEntity> = emptyList(),
    val undoneLogIds: Set<Long> = emptySet(),
    val isAiConfigured: Boolean = false,
    val isSending: Boolean = false,
    val webSearchEnabled: Boolean = true,
    val statusMessage: String? = null,
)

class AiChatViewModel(
    private val chatRepository: AiChatRepository,
    private val memoryRepository: AiMemoryRepository,
    private val duaRepository: DuaRepository,
    private val prefsRepository: UserPreferencesRepository,
    private val aiProvider: AIProvider,
    private val settingsAgentExecutor: SettingsAgentExecutor,
) : ViewModel() {

    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val chipListType = Types.newParameterizedType(List::class.java, AppliedAgentChip::class.java)
    private val chipListAdapter = moshi.adapter<List<AppliedAgentChip>>(chipListType)
    private val metadataEnvelopeAdapter = moshi.adapter(ChatMetadataEnvelope::class.java)

    private val _uiState = MutableStateFlow(AiChatUiState())
    val uiState: StateFlow<AiChatUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                chatRepository.messages,
                memoryRepository.memories,
                chatRepository.recentActionLogs,
                prefsRepository.aiSettings,
            ) { rawMessages, memories, logs, aiSettings ->
                val mappedMessages = rawMessages.map { mapMessage(it) }
                val undoneIds = logs.filter { it.isUndone }.map { it.id }.toSet()
                Triple(
                    mappedMessages,
                    Triple(memories, logs, undoneIds),
                    aiSettings.isConfigured,
                )
            }.flowOn(Dispatchers.Default)
                .collect { (mappedMessages, memLogsUndone, configured) ->
                    _uiState.update { state ->
                        state.copy(
                            messages = mappedMessages,
                            memories = memLogsUndone.first,
                            actionLogs = memLogsUndone.second,
                            undoneLogIds = memLogsUndone.third,
                            isAiConfigured = configured,
                        )
                    }
                }
        }
    }

    fun retryLastMessage() {
        val lastUserText = _uiState.value.messages.lastOrNull { it.role == "user" }?.content?.trim().orEmpty()
        if (lastUserText.isNotBlank() && !_uiState.value.isSending) {
            sendMessage(lastUserText)
        }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isBlank() || _uiState.value.isSending) return

        _uiState.update { it.copy(isSending = true, statusMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Persist user message immediately so chat feels responsive
                chatRepository.appendMessage(role = "user", content = text)

                val aiSettings = prefsRepository.getAiSettingsSnapshot()
                if (!aiSettings.isConfigured) {
                    chatRepository.appendMessage(
                        role = "assistant",
                        content = "AI চ্যাট ব্যবহার করতে সেটিংস থেকে আপনার AI API কনফিগার করুন।",
                    )
                    return@launch
                }
                val apiKey = prefsRepository.decryptApiKey(aiSettings)
                if (apiKey.isBlank()) {
                    chatRepository.appendMessage(
                        role = "assistant",
                        content = "সঠিক AI API Key পাওয়া যায়নি। সেটিংস থেকে আবার সংরক্ষণ করুন।",
                    )
                    return@launch
                }

                // Last 12 messages (already includes the user message we just persisted)
                val history = chatRepository.getLastMessagesForContext(limit = 12)
                    .map { AiChatHistoryMessage(role = it.role, content = it.content) }

                val memoryLines = memoryRepository.getPromptLines(maxItems = 24)
                val settingsSnapshot = buildSettingsSnapshot()

                // Compact catalog summary (no full texts) so agent can pin only verified Dua IDs
                val verifiedDuas = duaRepository.getVerifiedDuas()
                val catalogSummary = AiCatalogIndexBuilder.build(
                    verifiedDuas = verifiedDuas,
                    query = text,
                ).take(60).map { it.toCompactLine() }

                val currentTimeContext = buildCurrentTimeContext(verifiedDuas)

                val response = aiProvider.chatWithAgent(
                    config = AiApiConfig(
                        protocol = aiSettings.protocol,
                        baseUrl = aiSettings.baseUrl,
                        apiKey = apiKey,
                        modelName = aiSettings.modelName,
                    ),
                    historyLast12 = history,
                    userMemoryLines = memoryLines,
                    settingsSnapshot = settingsSnapshot,
                    catalogSummaryLines = catalogSummary,
                    enableWebSearch = _uiState.value.webSearchEnabled,
                    currentTimeContext = currentTimeContext,
                )

                when (response) {
                    is AiChatAgentResponse.Success -> {
                        // 1. Apply continuous-learning memory updates from chat
                        for (upd in response.memoryUpdates) {
                            when (upd.op.trim().lowercase()) {
                                "add" -> memoryRepository.addMemory(
                                    type = upd.type,
                                    text = upd.text,
                                    source = UserMemorySource.CHAT,
                                )
                                "remove" -> memoryRepository.removeByText(
                                    text = upd.text,
                                    type = upd.type,
                                )
                            }
                        }

                        // 2. Execute settings agent actions strictly through whitelist executor
                        val appliedChips = mutableListOf<AppliedAgentChip>()
                        val rejectedNotes = mutableListOf<String>()
                        for (action in response.actions) {
                            when (val outcome = settingsAgentExecutor.execute(action)) {
                                is AgentExecutionOutcome.Applied -> appliedChips.add(outcome.chip)
                                is AgentExecutionOutcome.Rejected -> rejectedNotes.add(outcome.reason)
                            }
                        }

                        val replyBody = buildString {
                            append(response.reply.ifBlank { "হয়েছে।" })
                            if (rejectedNotes.isNotEmpty()) {
                                append("\n\n(")
                                append(rejectedNotes.joinToString("; "))
                                append(")")
                            }
                        }
                        val metaJson = if (response.webSources.isNotEmpty() || response.usedWebSearch) {
                            runCatching {
                                metadataEnvelopeAdapter.toJson(
                                    ChatMetadataEnvelope(
                                        chips = appliedChips,
                                        sources = response.webSources,
                                        usedWebSearch = response.usedWebSearch,
                                    ),
                                )
                            }.getOrDefault("[]")
                        } else {
                            runCatching { chipListAdapter.toJson(appliedChips) }.getOrDefault("[]")
                        }
                        chatRepository.appendMessage(
                            role = "assistant",
                            content = replyBody,
                            appliedActionsJson = metaJson,
                        )
                    }

                    is AiChatAgentResponse.Failure -> {
                        chatRepository.appendMessage(
                            role = "assistant",
                            content = response.userSafeMessage,
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                chatRepository.appendMessage(
                    role = "assistant",
                    content = "দুঃখিত, এই মুহূর্তে AI চ্যাট সম্পন্ন করা যায়নি। ইন্টারনেট সংযোগ ও API সেটিংস যাচাই করুন।",
                )
            } finally {
                _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    fun undoAction(logId: Long) {
        viewModelScope.launch {
            val undone = settingsAgentExecutor.undoAction(logId)
            _uiState.update {
                it.copy(
                    statusMessage = if (undone) {
                        "পরিবর্তন পূর্বাবস্থায় ফিরিয়ে আনা হয়েছে"
                    } else {
                        "এই পরিবর্তনটি ইতিমধ্যে পূর্বাবস্থায় ফিরিয়ে নেওয়া হয়েছে বা সম্ভব নয়"
                    },
                )
            }
        }
    }

    fun addMemoryManual(type: String, text: String) {
        viewModelScope.launch {
            val saved = memoryRepository.addMemory(
                type = type,
                text = text,
                source = UserMemorySource.MANUAL,
            )
            _uiState.update {
                it.copy(
                    statusMessage = if (saved != null) "নতুন মেমোরি যোগ করা হয়েছে" else "সঠিক তথ্য লিখুন",
                )
            }
        }
    }

    fun updateMemory(id: String, type: String, text: String) {
        viewModelScope.launch {
            val ok = memoryRepository.updateMemory(id = id, type = type, text = text)
            _uiState.update {
                it.copy(
                    statusMessage = if (ok) "মেমোরি আপডেট হয়েছে" else "সঠিক তথ্য লিখুন",
                )
            }
        }
    }

    fun deleteMemory(id: String) {
        viewModelScope.launch {
            memoryRepository.removeById(id)
            _uiState.update { it.copy(statusMessage = "মেমোরি মুছে ফেলা হয়েছে") }
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            memoryRepository.clearAll()
            _uiState.update { it.copy(statusMessage = "AI এর শেখা সব মেমোরি মুছে ফেলা হয়েছে") }
        }
    }

    fun clearChat() {
        viewModelScope.launch {
            chatRepository.clearChat()
            _uiState.update { it.copy(statusMessage = "চ্যাট ইতিহাস মুছে ফেলা হয়েছে") }
        }
    }

    fun toggleWebSearch() {
        _uiState.update { state ->
            val next = !state.webSearchEnabled
            state.copy(
                webSearchEnabled = next,
                statusMessage = if (next) "Google ওয়েব সার্চ চালু হয়েছে" else "Google ওয়েব সার্চ বন্ধ হয়েছে",
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private suspend fun buildSettingsSnapshot(): String {
        val cfg = prefsRepository.getWidgetConfigSnapshot()
        val sleep = prefsRepository.getSleepScheduleSnapshot()
        val pinned = prefsRepository.getManualPinnedDuaIdSnapshot().orEmpty()
        return buildString {
            append("refreshIntervalMinutes=").append(cfg.refreshIntervalMinutes).append("; ")
            append("showCountdown=").append(cfg.showCountdown).append("; ")
            append("languages={arabic=").append(cfg.showArabic)
            append(",pronunciation=").append(cfg.showBengaliPronunciation)
            append(",bengali=").append(cfg.showBengaliMeaning)
            append(",english=").append(cfg.showEnglishTranslation).append("}; ")
            append("backgroundMode=").append(cfg.backgroundMode.key).append("; ")
            append("sleepSchedule={enabled=").append(sleep.enabled)
            append(",start=").append(sleep.startHHmm)
            append(",end=").append(sleep.endHHmm).append("}; ")
            append("pinnedDuaId=").append(pinned.ifBlank { "none" })
        }
    }

    private suspend fun buildCurrentTimeContext(
        verifiedDuas: List<com.example.data.local.db.DuaEntity>,
    ): String {
        val cal = java.util.Calendar.getInstance()
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val minute = cal.get(java.util.Calendar.MINUTE)
        val dayOfWeek = cal.get(java.util.Calendar.DAY_OF_WEEK)
        val scene = com.example.domain.model.ContextTimeSlot.fromHour(hour)
        val timeBn = com.example.domain.recommendation.LocalTimeSceneEngine.formatLocalTimeBn(hour, minute)
        val dayBn = com.example.domain.recommendation.LocalTimeSceneEngine.formatDayOfWeekBn(dayOfWeek)
        val clock24 = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"
        val activeDuaId = prefsRepository.getActiveDuaIdSnapshot()
        val activeDuaTitle = verifiedDuas.firstOrNull { it.id == activeDuaId }?.titleBn.orEmpty()
        val tz = cal.timeZone.id
        return buildString {
            append("localTimeBn=").append(timeBn)
            append(", clock24=").append(clock24)
            append(", dayBn=").append(dayBn)
            append(", timeScene=").append(scene.key).append(" (").append(scene.labelBn).append(" - ").append(scene.sceneCueBn).append(")")
            append(", timezone=").append(tz)
            if (activeDuaTitle.isNotBlank()) {
                append(", currentActiveDua=\"").append(activeDuaTitle).append("\"")
            }
        }
    }

    private fun mapMessage(entity: AiChatMessageEntity): ChatMessageUiItem {
        val raw = entity.appliedActionsJson.trim()
        val chips: List<AppliedAgentChip>
        val sources: List<AiWebSource>
        val usedWebSearch: Boolean
        when {
            raw.isBlank() || raw == "[]" -> {
                chips = emptyList()
                sources = emptyList()
                usedWebSearch = false
            }
            raw.startsWith("{") -> {
                val env = runCatching { metadataEnvelopeAdapter.fromJson(raw) }.getOrNull()
                chips = env?.chips.orEmpty()
                sources = env?.sources.orEmpty()
                usedWebSearch = env?.usedWebSearch == true
            }
            else -> {
                chips = runCatching { chipListAdapter.fromJson(raw) }.getOrNull().orEmpty()
                sources = emptyList()
                usedWebSearch = false
            }
        }
        return ChatMessageUiItem(
            id = entity.id,
            role = entity.role,
            content = entity.content,
            chips = chips,
            createdAt = entity.createdAt,
            webSources = sources,
            usedWebSearch = usedWebSearch,
        )
    }

    companion object {
        fun factory(app: AdaptiveDuaApplication): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return AiChatViewModel(
                        chatRepository = app.aiChatRepository,
                        memoryRepository = app.aiMemoryRepository,
                        duaRepository = app.duaRepository,
                        prefsRepository = app.prefsRepository,
                        aiProvider = app.aiProvider,
                        settingsAgentExecutor = app.settingsAgentExecutor,
                    ) as T
                }
            }
    }
}
