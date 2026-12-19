package com.example.domain.agent

import com.example.data.local.db.AgentActionLogEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.UserMemoryType
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.SleepScheduleConfig
import com.example.data.local.prefs.WidgetConfig
import com.example.data.remote.AiAgentActionDto
import com.example.domain.recommendation.SleepWindowEvaluator
import com.example.worker.RotationScheduler
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Applied action confirmation chip displayed in AI Chat with Undo button.
 */
@JsonClass(generateAdapter = true)
data class AppliedAgentChip(
    @Json(name = "logId") val logId: Long,
    @Json(name = "actionType") val actionType: String,
    @Json(name = "label") val label: String,
)

@JsonClass(generateAdapter = true)
internal data class UndoSnapshot(
    @Json(name = "actionType") val actionType: String,
    @Json(name = "prevIntervalMinutes") val prevIntervalMinutes: Int? = null,
    @Json(name = "prevAiIntervalFlag") val prevAiIntervalFlag: Boolean? = null,
    @Json(name = "prevSleepEnabled") val prevSleepEnabled: Boolean? = null,
    @Json(name = "prevSleepStart") val prevSleepStart: String? = null,
    @Json(name = "prevSleepEnd") val prevSleepEnd: String? = null,
    @Json(name = "prevAiSleepFlag") val prevAiSleepFlag: Boolean? = null,
    @Json(name = "prevArabic") val prevArabic: Boolean? = null,
    @Json(name = "prevPronunciation") val prevPronunciation: Boolean? = null,
    @Json(name = "prevBengali") val prevBengali: Boolean? = null,
    @Json(name = "prevEnglish") val prevEnglish: Boolean? = null,
    @Json(name = "prevBackgroundMode") val prevBackgroundMode: String? = null,
    @Json(name = "prevPinnedDuaId") val prevPinnedDuaId: String? = null,
    @Json(name = "prevShowCountdown") val prevShowCountdown: Boolean? = null,
    @Json(name = "memoryId") val memoryId: String? = null,
    @Json(name = "memoryType") val memoryType: String? = null,
    @Json(name = "memoryText") val memoryText: String? = null,
)

/**
 * Repository/system abstraction so SettingsAgentExecutor is 100% unit-testable.
 */
interface SettingsAgentGateway {
    suspend fun getWidgetConfig(): WidgetConfig
    suspend fun getSleepSchedule(): SleepScheduleConfig
    suspend fun getPinnedDuaId(): String?
    suspend fun getAiSetIntervalFlag(): Boolean
    suspend fun getAiSetSleepFlag(): Boolean
    suspend fun getVerifiedDuaById(id: String): DuaEntity?

    suspend fun setRefreshInterval(minutes: Int, setByAi: Boolean)
    suspend fun setSleepSchedule(schedule: SleepScheduleConfig, setByAi: Boolean)
    suspend fun setWidgetLanguages(arabic: Boolean, pronunciation: Boolean, bengali: Boolean, english: Boolean)
    suspend fun setBackgroundMode(mode: BackgroundUpdateMode)
    suspend fun pinDua(dua: DuaEntity)
    suspend fun unpinDua()
    suspend fun setCountdownVisible(visible: Boolean)
    suspend fun addMemory(type: String, text: String): String?
    suspend fun removeMemoryById(id: String)
    suspend fun removeMemoryByText(type: String?, text: String): String?

    suspend fun logAction(actionType: String, summaryBn: String, payloadJson: String, undoJson: String): Long
    suspend fun getActionLog(logId: Long): AgentActionLogEntity?
    suspend fun markActionUndone(logId: Long)
    suspend fun onWidgetStateChanged()
}

sealed class AgentExecutionOutcome {
    data class Applied(val chip: AppliedAgentChip) : AgentExecutionOutcome()
    data class Rejected(val reason: String) : AgentExecutionOutcome()
}

/**
 * Strict whitelist executor for autonomous AI settings actions.
 * Rejects any action outside the whitelist and validates all ranges, formats, and verified dua IDs.
 */
class SettingsAgentExecutor(
    private val gateway: SettingsAgentGateway,
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) {
    private val undoAdapter = moshi.adapter(UndoSnapshot::class.java)
    private val dtoAdapter = moshi.adapter(AiAgentActionDto::class.java)

    suspend fun execute(action: AiAgentActionDto): AgentExecutionOutcome {
        val name = action.name?.trim()?.lowercase().orEmpty()
        if (name !in WHITELIST) {
            return AgentExecutionOutcome.Rejected("অসমর্থিত অ্যাকশন '$name' প্রত্যাখ্যান করা হয়েছে")
        }
        val payloadJson = runCatching { dtoAdapter.toJson(action) }.getOrDefault("{}")

        return when (name) {
            "set_refresh_interval" -> {
                val mins = action.minutes
                    ?: return AgentExecutionOutcome.Rejected("রিফ্রেশ ইন্টারভালের মান পাওয়া যায়নি")
                if (mins !in RotationScheduler.MIN_INTERVAL_MINUTES..RotationScheduler.MAX_INTERVAL_MINUTES) {
                    return AgentExecutionOutcome.Rejected("রিফ্রেশ সময় ১৫ থেকে ১৪৪০ মিনিটের মধ্যে হতে হবে")
                }
                val prevCfg = gateway.getWidgetConfig()
                val prevFlag = gateway.getAiSetIntervalFlag()
                val undo = UndoSnapshot(
                    actionType = name,
                    prevIntervalMinutes = prevCfg.refreshIntervalMinutes,
                    prevAiIntervalFlag = prevFlag,
                )
                gateway.setRefreshInterval(mins, setByAi = true)
                gateway.onWidgetStateChanged()
                val label = "রিফ্রেশ $mins মিনিট"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "set_sleep_schedule" -> {
                val enabled = action.enabled
                    ?: return AgentExecutionOutcome.Rejected("ঘুমের শিডিউলের অবস্থা পাওয়া যায়নি")
                val prev = gateway.getSleepSchedule()
                val start = action.startHHmm?.trim().takeIf { !it.isNullOrBlank() } ?: prev.startHHmm
                val end = action.endHHmm?.trim().takeIf { !it.isNullOrBlank() } ?: prev.endHHmm
                if (!SleepWindowEvaluator.isValidHHmm(start) || !SleepWindowEvaluator.isValidHHmm(end)) {
                    return AgentExecutionOutcome.Rejected("সময় HH:mm ফরম্যাটে হতে হবে (যেমন 22:30)")
                }
                val prevFlag = gateway.getAiSetSleepFlag()
                val undo = UndoSnapshot(
                    actionType = name,
                    prevSleepEnabled = prev.enabled,
                    prevSleepStart = prev.startHHmm,
                    prevSleepEnd = prev.endHHmm,
                    prevAiSleepFlag = prevFlag,
                )
                gateway.setSleepSchedule(SleepScheduleConfig(enabled, start, end), setByAi = true)
                val label = if (enabled) "ঘুমের সময় $start–$end" else "ঘুমের সময় বন্ধ"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "set_widget_languages" -> {
                val prev = gateway.getWidgetConfig()
                val ar = action.arabic ?: prev.showArabic
                val pron = action.pronunciation ?: prev.showBengaliPronunciation
                val bn = action.bengali ?: prev.showBengaliMeaning
                val en = action.english ?: prev.showEnglishTranslation
                if (!ar && !pron && !bn && !en) {
                    return AgentExecutionOutcome.Rejected("উইজেটে অন্তত একটি ভাষা চালু থাকতে হবে")
                }
                val undo = UndoSnapshot(
                    actionType = name,
                    prevArabic = prev.showArabic,
                    prevPronunciation = prev.showBengaliPronunciation,
                    prevBengali = prev.showBengaliMeaning,
                    prevEnglish = prev.showEnglishTranslation,
                )
                gateway.setWidgetLanguages(ar, pron, bn, en)
                gateway.onWidgetStateChanged()
                val active = buildList {
                    if (ar) add("আরবি")
                    if (pron) add("উচ্চারণ")
                    if (bn) add("বাংলা")
                    if (en) add("ইংরেজি")
                }.joinToString("+")
                val label = "ভাষা: $active"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "set_background_mode" -> {
                val rawMode = action.mode?.trim()?.uppercase().orEmpty()
                val targetMode = when (rawMode) {
                    "AUTO" -> BackgroundUpdateMode.AI_RECOMMENDED
                    "MANUAL" -> BackgroundUpdateMode.MANUAL
                    else -> return AgentExecutionOutcome.Rejected("ব্যাকগ্রাউন্ড মোড AUTO বা MANUAL হতে হবে")
                }
                val prev = gateway.getWidgetConfig()
                val undo = UndoSnapshot(
                    actionType = name,
                    prevBackgroundMode = prev.backgroundMode.key,
                )
                gateway.setBackgroundMode(targetMode)
                gateway.onWidgetStateChanged()
                val label = if (targetMode == BackgroundUpdateMode.MANUAL) "মোড: ম্যানুয়াল লক" else "মোড: অটো"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "pin_dua" -> {
                val id = action.id?.trim().orEmpty()
                val dua = if (id.isNotBlank()) gateway.getVerifiedDuaById(id) else null
                if (dua == null) {
                    return AgentExecutionOutcome.Rejected("যাচাইকৃত দোয়া ID পাওয়া যায়নি")
                }
                val prevPin = gateway.getPinnedDuaId()
                val undo = UndoSnapshot(actionType = name, prevPinnedDuaId = prevPin ?: "")
                gateway.pinDua(dua)
                gateway.onWidgetStateChanged()
                val label = "পিন: ${dua.titleBn.take(24)}"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "unpin_dua" -> {
                val prevPin = gateway.getPinnedDuaId()
                val undo = UndoSnapshot(actionType = name, prevPinnedDuaId = prevPin ?: "")
                gateway.unpinDua()
                gateway.onWidgetStateChanged()
                val label = "পিন সরানো হয়েছে"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "set_countdown_visible" -> {
                val visible = action.visible
                    ?: return AgentExecutionOutcome.Rejected("কাউন্টডাউনের মান পাওয়া যায়নি")
                val prev = gateway.getWidgetConfig()
                val undo = UndoSnapshot(actionType = name, prevShowCountdown = prev.showCountdown)
                gateway.setCountdownVisible(visible)
                gateway.onWidgetStateChanged()
                val label = if (visible) "কাউন্টডাউন চালু" else "কাউন্টডাউন বন্ধ"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "add_memory" -> {
                val type = UserMemoryType.normalize(action.type)
                    ?: return AgentExecutionOutcome.Rejected("অবৈধ মেমোরি টাইপ")
                val text = action.text?.trim()?.take(160).orEmpty()
                if (text.isBlank()) return AgentExecutionOutcome.Rejected("মেমোরি টেক্সট খালি")
                val memId = gateway.addMemory(type, text)
                    ?: return AgentExecutionOutcome.Rejected("মেমোরি সংরক্ষণ করা যায়নি")
                val undo = UndoSnapshot(actionType = name, memoryId = memId, memoryType = type, memoryText = text)
                val label = "শেখা: ${text.take(22)}"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            "remove_memory" -> {
                val text = action.text?.trim().orEmpty()
                val id = action.id?.trim().orEmpty()
                if (id.isNotBlank()) {
                    gateway.removeMemoryById(id)
                } else if (text.isNotBlank()) {
                    gateway.removeMemoryByText(action.type, text)
                } else {
                    return AgentExecutionOutcome.Rejected("কোন মেমোরি মুছতে হবে স্পষ্ট নয়")
                }
                val undo = UndoSnapshot(
                    actionType = name,
                    memoryType = UserMemoryType.normalize(action.type) ?: UserMemoryType.TOPIC,
                    memoryText = text,
                )
                val label = "মেমোরি মুছে ফেলা"
                val logId = gateway.logAction(name, label, payloadJson, undoAdapter.toJson(undo))
                AgentExecutionOutcome.Applied(AppliedAgentChip(logId, name, label))
            }

            else -> AgentExecutionOutcome.Rejected("অসমর্থিত অ্যাকশন")
        }
    }

    suspend fun undoAction(logId: Long): Boolean {
        val log = gateway.getActionLog(logId) ?: return false
        if (log.isUndone) return false
        val snap = runCatching { undoAdapter.fromJson(log.undoJson) }.getOrNull() ?: return false

        when (snap.actionType) {
            "set_refresh_interval" -> {
                val prev = snap.prevIntervalMinutes ?: return false
                gateway.setRefreshInterval(prev, setByAi = snap.prevAiIntervalFlag ?: false)
                gateway.onWidgetStateChanged()
            }
            "set_sleep_schedule" -> {
                val prev = SleepScheduleConfig(
                    enabled = snap.prevSleepEnabled ?: false,
                    startHHmm = snap.prevSleepStart ?: "22:30",
                    endHHmm = snap.prevSleepEnd ?: "05:30",
                )
                gateway.setSleepSchedule(prev, setByAi = snap.prevAiSleepFlag ?: false)
            }
            "set_widget_languages" -> {
                gateway.setWidgetLanguages(
                    arabic = snap.prevArabic ?: true,
                    pronunciation = snap.prevPronunciation ?: true,
                    bengali = snap.prevBengali ?: true,
                    english = snap.prevEnglish ?: false,
                )
                gateway.onWidgetStateChanged()
            }
            "set_background_mode" -> {
                gateway.setBackgroundMode(BackgroundUpdateMode.fromKey(snap.prevBackgroundMode))
                gateway.onWidgetStateChanged()
            }
            "pin_dua", "unpin_dua" -> {
                val prevId = snap.prevPinnedDuaId.orEmpty()
                if (prevId.isBlank()) {
                    gateway.unpinDua()
                } else {
                    gateway.getVerifiedDuaById(prevId)?.let { gateway.pinDua(it) }
                }
                gateway.onWidgetStateChanged()
            }
            "set_countdown_visible" -> {
                gateway.setCountdownVisible(snap.prevShowCountdown ?: true)
                gateway.onWidgetStateChanged()
            }
            "add_memory" -> {
                snap.memoryId?.let { gateway.removeMemoryById(it) }
            }
            "remove_memory" -> {
                if (!snap.memoryText.isNullOrBlank()) {
                    gateway.addMemory(snap.memoryType ?: UserMemoryType.TOPIC, snap.memoryText)
                }
            }
            else -> return false
        }
        gateway.markActionUndone(logId)
        return true
    }

    companion object {
        val WHITELIST = setOf(
            "set_refresh_interval",
            "set_sleep_schedule",
            "set_widget_languages",
            "set_background_mode",
            "pin_dua",
            "unpin_dua",
            "set_countdown_visible",
            "add_memory",
            "remove_memory",
        )
    }
}
