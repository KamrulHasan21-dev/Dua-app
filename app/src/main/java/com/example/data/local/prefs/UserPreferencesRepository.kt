package com.example.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.security.SecretCrypto
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.adaptiveDuaDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "adaptive_dua_prefs",
)

class UserPreferencesRepository(
    private val context: Context,
    private val secretCrypto: SecretCrypto,
) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SEED_INITIALIZED = booleanPreferencesKey("seed_initialized")
        val BG_SEED_INITIALIZED = booleanPreferencesKey("bg_seed_initialized")
        val ACTIVE_DUA_ID = stringPreferencesKey("active_dua_id")
        val MANUAL_PINNED_DUA_ID = stringPreferencesKey("manual_pinned_dua_id")
        val ACTIVE_REASON = stringPreferencesKey("active_reason")
        val ACTIVE_SOURCE = stringPreferencesKey("active_source")
        val WIDGET_REVISION = longPreferencesKey("widget_revision")
        val LAST_ROTATION_AT = longPreferencesKey("w_last_rotation_at")
        val NEXT_ROTATION_AT = longPreferencesKey("w_next_rotation_at")

        // Widget config
        val SHOW_ARABIC = booleanPreferencesKey("w_show_arabic")
        val SHOW_BN_PRON = booleanPreferencesKey("w_show_bn_pron")
        val SHOW_BN_MEANING = booleanPreferencesKey("w_show_bn_meaning")
        val SHOW_EN = booleanPreferencesKey("w_show_en")
        val SHOW_TITLE = booleanPreferencesKey("w_show_title")
        val LANGUAGE_MODE = stringPreferencesKey("w_language_mode")
        val FONT_FAMILY = stringPreferencesKey("w_font_family")
        val TEXT_SIZE_SP = floatPreferencesKey("w_text_size_sp")
        val ARABIC_TEXT_SIZE_SP = floatPreferencesKey("w_arabic_text_size_sp")
        val FONT_WEIGHT = stringPreferencesKey("w_font_weight")
        val IS_ITALIC = booleanPreferencesKey("w_is_italic")
        val LINE_SPACING_MULTIPLIER = floatPreferencesKey("w_line_spacing")
        val TEXT_ALIGN = stringPreferencesKey("w_text_align")
        val TEXT_COLOR_HEX = longPreferencesKey("w_text_color_hex")
        val BG_TYPE = stringPreferencesKey("w_bg_type")
        val GRADIENT_START_HEX = longPreferencesKey("w_grad_start_hex")
        val GRADIENT_END_HEX = longPreferencesKey("w_grad_end_hex")
        val SOLID_COLOR_HEX = longPreferencesKey("w_solid_color_hex")
        val CUSTOM_IMAGE_PATH = stringPreferencesKey("w_custom_image_path")
        val BG_ALPHA = floatPreferencesKey("w_bg_alpha")
        val CORNER_RADIUS_DP = floatPreferencesKey("w_corner_radius_dp")
        val BG_MODE = stringPreferencesKey("w_bg_mode")
        val MANUAL_CATEGORY = stringPreferencesKey("w_manual_category")
        val REFRESH_INTERVAL_MIN = intPreferencesKey("w_refresh_interval_min")
        val SHOW_COUNTDOWN = booleanPreferencesKey("w_show_countdown")
        val ACTIVE_BG_ID = stringPreferencesKey("w_active_bg_id")
        val DYNAMIC_BG_MODE = stringPreferencesKey("w_dynamic_bg_mode")
        val AUTO_CHANGE_BG_WITH_DUA = booleanPreferencesKey("w_auto_change_bg_with_dua")

        // Compact AI-managed sleep schedule (no old bedtime card)
        val SLEEP_ENABLED = booleanPreferencesKey("s_sleep_enabled")
        val SLEEP_START_HHMM = stringPreferencesKey("s_sleep_start_hhmm")
        val SLEEP_END_HHMM = stringPreferencesKey("s_sleep_end_hhmm")
        val AI_SET_INTERVAL = booleanPreferencesKey("s_ai_set_interval")
        val AI_SET_SLEEP = booleanPreferencesKey("s_ai_set_sleep")

        // Personal context (kept readable for backward-compatible .adbak backup restore)
        val ROUTINE_NOTE = stringPreferencesKey("ctx_routine_note")
        val SLEEP_HOUR = intPreferencesKey("ctx_sleep_hour")
        val WAKE_HOUR = intPreferencesKey("ctx_wake_hour")
        val FOCUS_KEYWORDS = stringPreferencesKey("ctx_focus_keywords")
        val HAS_USER_SLEEP_SCHEDULE = booleanPreferencesKey("ctx_has_user_sleep_schedule")

        // App behavior (kept readable for backward-compatible .adbak backup restore)
        val CHANGE_DUA_ON_APP_OPEN = booleanPreferencesKey("b_change_dua_on_app_open")
        val REFRESH_ON_DEVICE_UNLOCK = booleanPreferencesKey("b_refresh_on_device_unlock")
        val BEDTIME_PROTECTION_ENABLED = booleanPreferencesKey("b_bedtime_enabled")
        val BEDTIME_START_HOUR = intPreferencesKey("b_bedtime_start_hour")
        val BEDTIME_START_MINUTE = intPreferencesKey("b_bedtime_start_min")
        val BEDTIME_END_HOUR = intPreferencesKey("b_bedtime_end_hour")
        val BEDTIME_END_MINUTE = intPreferencesKey("b_bedtime_end_min")
        val BEDTIME_OVERRIDE_ACTIVE = booleanPreferencesKey("b_bedtime_override")
        val BEDTIME_DUA_ID = stringPreferencesKey("b_bedtime_dua_id")
        val LAST_FOREGROUND_SESSION_ID = longPreferencesKey("b_last_fg_session_id")
        val BEDTIME_HAS_CUSTOM_SCHEDULE = booleanPreferencesKey("b_bedtime_custom_schedule")

        // AI settings
        val AI_PROTOCOL = stringPreferencesKey("ai_protocol")
        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_MODEL_NAME = stringPreferencesKey("ai_model_name")
        val AI_ENCRYPTED_KEY = stringPreferencesKey("ai_encrypted_key")
        val AI_ENABLED = booleanPreferencesKey("ai_enabled")
        val PERSONALIZATION_ENABLED = booleanPreferencesKey("ai_personalization_enabled")
        val LAST_AI_CALL_TS = longPreferencesKey("ai_last_call_ts")
        val LAST_AI_DUA_ID = stringPreferencesKey("ai_last_dua_id")
        val LAST_AI_SIGNATURE = stringPreferencesKey("ai_last_signature")

        // Voice / Audio playback settings
        val VOICE_RECITER_ID = stringPreferencesKey("voice_reciter_id")
        val VOICE_SPEED = floatPreferencesKey("voice_speed")
        val VOICE_REPEAT_COUNT = intPreferencesKey("voice_repeat_count")
        val VOICE_AUTO_PLAY = booleanPreferencesKey("voice_auto_play")
        val VOICE_READ_BN_MEANING = booleanPreferencesKey("voice_read_bn_meaning")

        // Floating AI bubble settings
        val AI_BUBBLE_ENABLED = booleanPreferencesKey("ai_bubble_enabled")
        val AI_BUBBLE_EDGE_RIGHT = booleanPreferencesKey("ai_bubble_edge_right")
        val AI_BUBBLE_Y_FRACTION = floatPreferencesKey("ai_bubble_y_fraction")
    }

    val themeMode: Flow<AppThemeMode> = context.adaptiveDuaDataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val widgetConfig: Flow<WidgetConfig> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapWidgetConfig(prefs)
    }

    val personalContext: Flow<PersonalContextConfig> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapPersonalContext(prefs)
    }

    val appBehaviorConfig: Flow<AppBehaviorConfig> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapAppBehavior(prefs)
    }

    val aiSettings: Flow<AiApiSettings> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapAiSettings(prefs)
    }

    val activeDuaId: Flow<String?> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_DUA_ID]
    }

    val manualPinnedDuaId: Flow<String?> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.MANUAL_PINNED_DUA_ID]
    }

    val activeReason: Flow<String> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_REASON] ?: ""
    }

    val activeSource: Flow<String> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.ACTIVE_SOURCE] ?: "LOCAL"
    }

    val nextRotationAt: Flow<Long> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.NEXT_ROTATION_AT] ?: 0L
    }

    val sleepSchedule: Flow<SleepScheduleConfig> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapSleepSchedule(prefs)
    }

    val aiManagedMeta: Flow<AiManagedSettingsMeta> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapAiManagedMeta(prefs)
    }

    val voiceSettings: Flow<VoiceSettings> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapVoiceSettings(prefs)
    }

    val aiBubbleSettings: Flow<AiBubbleSettings> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapAiBubbleSettings(prefs)
    }

    suspend fun isSeedInitialized(): Boolean =
        context.adaptiveDuaDataStore.data.first()[Keys.SEED_INITIALIZED] ?: false

    suspend fun markSeedInitialized(initialized: Boolean = true) {
        context.adaptiveDuaDataStore.edit { it[Keys.SEED_INITIALIZED] = initialized }
    }

    suspend fun isBackgroundSeedInitialized(): Boolean =
        context.adaptiveDuaDataStore.data.first()[Keys.BG_SEED_INITIALIZED] ?: false

    suspend fun markBackgroundSeedInitialized(initialized: Boolean = true) {
        context.adaptiveDuaDataStore.edit { it[Keys.BG_SEED_INITIALIZED] = initialized }
    }

    suspend fun getThemeModeSnapshot(): AppThemeMode =
        AppThemeMode.fromKey(context.adaptiveDuaDataStore.data.first()[Keys.THEME_MODE])

    suspend fun getWidgetConfigSnapshot(): WidgetConfig =
        mapWidgetConfig(context.adaptiveDuaDataStore.data.first())

    suspend fun getPersonalContextSnapshot(): PersonalContextConfig =
        mapPersonalContext(context.adaptiveDuaDataStore.data.first())

    suspend fun getAppBehaviorSnapshot(): AppBehaviorConfig =
        mapAppBehavior(context.adaptiveDuaDataStore.data.first())

    suspend fun getAiSettingsSnapshot(): AiApiSettings =
        mapAiSettings(context.adaptiveDuaDataStore.data.first())

    suspend fun getManualPinnedDuaIdSnapshot(): String? =
        context.adaptiveDuaDataStore.data.first()[Keys.MANUAL_PINNED_DUA_ID]

    suspend fun getActiveDuaIdSnapshot(): String? =
        context.adaptiveDuaDataStore.data.first()[Keys.ACTIVE_DUA_ID]

    suspend fun getActiveReasonSnapshot(): String =
        context.adaptiveDuaDataStore.data.first()[Keys.ACTIVE_REASON] ?: ""

    suspend fun getActiveSourceSnapshot(): String =
        context.adaptiveDuaDataStore.data.first()[Keys.ACTIVE_SOURCE] ?: "LOCAL"

    suspend fun getLastRotationAtSnapshot(): Long =
        context.adaptiveDuaDataStore.data.first()[Keys.LAST_ROTATION_AT] ?: 0L

    suspend fun getNextRotationAtSnapshot(): Long =
        context.adaptiveDuaDataStore.data.first()[Keys.NEXT_ROTATION_AT] ?: 0L

    suspend fun getRefreshIntervalMinutesSnapshot(): Int =
        (context.adaptiveDuaDataStore.data.first()[Keys.REFRESH_INTERVAL_MIN] ?: 20).coerceIn(15, 1440)

    suspend fun getSleepScheduleSnapshot(): SleepScheduleConfig =
        mapSleepSchedule(context.adaptiveDuaDataStore.data.first())

    suspend fun getAiManagedMetaSnapshot(): AiManagedSettingsMeta =
        mapAiManagedMeta(context.adaptiveDuaDataStore.data.first())

    suspend fun getVoiceSettingsSnapshot(): VoiceSettings =
        mapVoiceSettings(context.adaptiveDuaDataStore.data.first())

    suspend fun getAiBubbleSettingsSnapshot(): AiBubbleSettings =
        mapAiBubbleSettings(context.adaptiveDuaDataStore.data.first())

    suspend fun saveVoiceSettings(settings: VoiceSettings) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.VOICE_RECITER_ID] = ReciterOption.byId(settings.reciterId).editionId
            prefs[Keys.VOICE_SPEED] = VoiceSettings.sanitizeSpeed(settings.playbackSpeed)
            prefs[Keys.VOICE_REPEAT_COUNT] = VoiceSettings.sanitizeRepeat(settings.repeatCount)
            prefs[Keys.VOICE_AUTO_PLAY] = settings.autoPlay
            prefs[Keys.VOICE_READ_BN_MEANING] = settings.readBengaliMeaning
        }
    }

    suspend fun saveAiBubbleEnabled(enabled: Boolean) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.AI_BUBBLE_ENABLED] = enabled
        }
    }

    suspend fun saveAiBubblePosition(edgeRight: Boolean, yFraction: Float) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.AI_BUBBLE_EDGE_RIGHT] = edgeRight
            prefs[Keys.AI_BUBBLE_Y_FRACTION] = yFraction.coerceIn(0.08f, 0.90f)
        }
    }

    suspend fun saveLastRotationAt(timestampMs: Long) {
        context.adaptiveDuaDataStore.edit { prefs ->
            val interval = (prefs[Keys.REFRESH_INTERVAL_MIN] ?: 20).coerceIn(15, 1440)
            prefs[Keys.LAST_ROTATION_AT] = timestampMs
            prefs[Keys.NEXT_ROTATION_AT] = timestampMs + interval * 60_000L
        }
    }

    suspend fun saveNextRotationAt(timestampMs: Long) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.NEXT_ROTATION_AT] = timestampMs
        }
    }

    suspend fun saveRefreshIntervalMinutes(minutes: Int, setByAi: Boolean? = null) {
        val safe = minutes.coerceIn(15, 1440)
        val now = System.currentTimeMillis()
        context.adaptiveDuaDataStore.edit { prefs ->
            val last = prefs[Keys.LAST_ROTATION_AT]?.takeIf { it > 0L } ?: now
            prefs[Keys.REFRESH_INTERVAL_MIN] = safe
            prefs[Keys.NEXT_ROTATION_AT] = if (last + safe * 60_000L > now) {
                last + safe * 60_000L
            } else {
                now + safe * 60_000L
            }
            if (setByAi != null) {
                prefs[Keys.AI_SET_INTERVAL] = setByAi
            }
            prefs[Keys.WIDGET_REVISION] = (prefs[Keys.WIDGET_REVISION] ?: 0L) + 1L
        }
    }

    suspend fun saveShowCountdown(visible: Boolean) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.SHOW_COUNTDOWN] = visible
            prefs[Keys.WIDGET_REVISION] = (prefs[Keys.WIDGET_REVISION] ?: 0L) + 1L
        }
    }

    suspend fun saveSleepSchedule(schedule: SleepScheduleConfig, setByAi: Boolean? = null) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.SLEEP_ENABLED] = schedule.enabled
            prefs[Keys.SLEEP_START_HHMM] = schedule.startHHmm
            prefs[Keys.SLEEP_END_HHMM] = schedule.endHHmm
            if (setByAi != null) {
                prefs[Keys.AI_SET_SLEEP] = setByAi
            }
        }
    }

    suspend fun resetSleepSchedule() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.SLEEP_ENABLED] = false
            prefs[Keys.SLEEP_START_HHMM] = "22:30"
            prefs[Keys.SLEEP_END_HHMM] = "05:30"
            prefs[Keys.AI_SET_SLEEP] = false
        }
    }

    suspend fun resetAiIntervalFlag() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.AI_SET_INTERVAL] = false
        }
    }

    suspend fun saveThemeMode(mode: AppThemeMode) {
        context.adaptiveDuaDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun saveWidgetConfig(config: WidgetConfig) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.SHOW_ARABIC] = config.showArabic
            prefs[Keys.SHOW_BN_PRON] = config.showBengaliPronunciation
            prefs[Keys.SHOW_BN_MEANING] = config.showBengaliMeaning
            prefs[Keys.SHOW_EN] = config.showEnglishTranslation
            prefs[Keys.SHOW_TITLE] = config.showTitle
            prefs[Keys.LANGUAGE_MODE] = config.languageMode.key
            prefs[Keys.FONT_FAMILY] = config.fontFamily
            prefs[Keys.TEXT_SIZE_SP] = config.textSizeSp
            prefs[Keys.ARABIC_TEXT_SIZE_SP] = config.arabicTextSizeSp
            prefs[Keys.FONT_WEIGHT] = config.fontWeight.key
            prefs[Keys.IS_ITALIC] = config.isItalic
            prefs[Keys.LINE_SPACING_MULTIPLIER] = config.lineSpacingMultiplier
            prefs[Keys.TEXT_ALIGN] = config.textAlign.key
            prefs[Keys.TEXT_COLOR_HEX] = config.textColorHex
            prefs[Keys.BG_TYPE] = config.backgroundType.key
            prefs[Keys.GRADIENT_START_HEX] = config.gradientStartHex
            prefs[Keys.GRADIENT_END_HEX] = config.gradientEndHex
            prefs[Keys.SOLID_COLOR_HEX] = config.solidColorHex
            if (config.customImagePath.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_IMAGE_PATH)
            } else {
                prefs[Keys.CUSTOM_IMAGE_PATH] = config.customImagePath
            }
            prefs[Keys.BG_ALPHA] = config.backgroundAlpha
            prefs[Keys.CORNER_RADIUS_DP] = config.cornerRadiusDp
            prefs[Keys.BG_MODE] = config.backgroundMode.key
            prefs[Keys.MANUAL_CATEGORY] = config.manualCategory
            prefs[Keys.REFRESH_INTERVAL_MIN] = config.refreshIntervalMinutes.coerceIn(15, 1440)
            prefs[Keys.SHOW_COUNTDOWN] = config.showCountdown
            prefs[Keys.ACTIVE_BG_ID] = config.activeBackgroundId
            prefs[Keys.DYNAMIC_BG_MODE] = config.dynamicBackgroundMode.key
            prefs[Keys.AUTO_CHANGE_BG_WITH_DUA] = config.autoChangeBackgroundWithDua
            prefs[Keys.WIDGET_REVISION] = (prefs[Keys.WIDGET_REVISION] ?: 0L) + 1L
        }
    }

    suspend fun setActiveDua(duaId: String, reason: String, source: String, manualPin: Boolean = false) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_DUA_ID] = duaId
            prefs[Keys.ACTIVE_REASON] = reason
            prefs[Keys.ACTIVE_SOURCE] = source
            if (manualPin) {
                prefs[Keys.MANUAL_PINNED_DUA_ID] = duaId
            }
            prefs[Keys.WIDGET_REVISION] = (prefs[Keys.WIDGET_REVISION] ?: 0L) + 1L
        }
    }

    suspend fun clearManualPin() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs.remove(Keys.MANUAL_PINNED_DUA_ID)
            prefs[Keys.WIDGET_REVISION] = (prefs[Keys.WIDGET_REVISION] ?: 0L) + 1L
        }
    }

    suspend fun bumpWidgetRevision() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.WIDGET_REVISION] = (prefs[Keys.WIDGET_REVISION] ?: 0L) + 1L
        }
    }

    suspend fun savePersonalContext(ctx: PersonalContextConfig) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.ROUTINE_NOTE] = ctx.routineNote.trim()
            prefs[Keys.SLEEP_HOUR] = ctx.preferredSleepHour.coerceIn(0, 23)
            prefs[Keys.WAKE_HOUR] = ctx.preferredWakeHour.coerceIn(0, 23)
            prefs[Keys.FOCUS_KEYWORDS] = ctx.focusKeywords.trim()
            prefs[Keys.HAS_USER_SLEEP_SCHEDULE] = ctx.hasUserConfiguredSleepSchedule
        }
    }

    suspend fun clearPersonalContext() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs.remove(Keys.ROUTINE_NOTE)
            prefs.remove(Keys.SLEEP_HOUR)
            prefs.remove(Keys.WAKE_HOUR)
            prefs.remove(Keys.FOCUS_KEYWORDS)
            prefs.remove(Keys.HAS_USER_SLEEP_SCHEDULE)
        }
    }

    suspend fun saveAppBehavior(behavior: AppBehaviorConfig) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.CHANGE_DUA_ON_APP_OPEN] = behavior.changeDuaOnAppOpen
            prefs[Keys.REFRESH_ON_DEVICE_UNLOCK] = behavior.refreshOnDeviceUnlock
            prefs[Keys.BEDTIME_PROTECTION_ENABLED] = behavior.bedtimeProtectionEnabled
            prefs[Keys.BEDTIME_START_HOUR] = behavior.bedtimeStartHour.coerceIn(0, 23)
            prefs[Keys.BEDTIME_START_MINUTE] = behavior.bedtimeStartMinute.coerceIn(0, 59)
            prefs[Keys.BEDTIME_END_HOUR] = behavior.bedtimeEndHour.coerceIn(0, 23)
            prefs[Keys.BEDTIME_END_MINUTE] = behavior.bedtimeEndMinute.coerceIn(0, 59)
            prefs[Keys.BEDTIME_OVERRIDE_ACTIVE] = behavior.bedtimeOverrideActive
            prefs[Keys.BEDTIME_DUA_ID] = behavior.bedtimeDuaId
            prefs[Keys.LAST_FOREGROUND_SESSION_ID] = behavior.lastForegroundSessionId
            prefs[Keys.BEDTIME_HAS_CUSTOM_SCHEDULE] = behavior.bedtimeHasCustomSchedule
        }
    }

    suspend fun updateLastForegroundSessionId(sessionId: Long) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.LAST_FOREGROUND_SESSION_ID] = sessionId
        }
    }

    suspend fun saveAiApiConfig(
        protocol: String,
        baseUrl: String,
        modelName: String,
        rawApiKey: String?,
        aiEnabled: Boolean,
    ) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.AI_PROTOCOL] = protocol.trim().ifEmpty { "OpenAI-Compatible" }
            prefs[Keys.AI_BASE_URL] = baseUrl.trim().trimEnd('/')
            prefs[Keys.AI_MODEL_NAME] = modelName.trim()
            if (rawApiKey != null && rawApiKey.isNotBlank()) {
                prefs[Keys.AI_ENCRYPTED_KEY] = secretCrypto.encrypt(rawApiKey.trim())
            }
            prefs[Keys.AI_ENABLED] = aiEnabled
        }
    }

    suspend fun setAiEnabled(enabled: Boolean) {
        context.adaptiveDuaDataStore.edit { it[Keys.AI_ENABLED] = enabled }
    }

    suspend fun setPersonalizationEnabled(enabled: Boolean) {
        context.adaptiveDuaDataStore.edit { it[Keys.PERSONALIZATION_ENABLED] = enabled }
    }

    suspend fun recordAiSelection(duaId: String, signature: String, timestamp: Long) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.LAST_AI_CALL_TS] = timestamp
            prefs[Keys.LAST_AI_DUA_ID] = duaId
            prefs[Keys.LAST_AI_SIGNATURE] = signature
        }
    }

    suspend fun deleteAiApiConfig() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs.remove(Keys.AI_BASE_URL)
            prefs.remove(Keys.AI_MODEL_NAME)
            prefs.remove(Keys.AI_ENCRYPTED_KEY)
            prefs[Keys.AI_ENABLED] = false
            prefs.remove(Keys.LAST_AI_CALL_TS)
            prefs.remove(Keys.LAST_AI_DUA_ID)
            prefs.remove(Keys.LAST_AI_SIGNATURE)
        }
    }

    fun decryptApiKey(settings: AiApiSettings): String =
        secretCrypto.decrypt(settings.encryptedApiKey)

    private fun mapWidgetConfig(prefs: Preferences): WidgetConfig = WidgetConfig(
        showArabic = prefs[Keys.SHOW_ARABIC] ?: true,
        showBengaliPronunciation = prefs[Keys.SHOW_BN_PRON] ?: true,
        showBengaliMeaning = prefs[Keys.SHOW_BN_MEANING] ?: true,
        showEnglishTranslation = prefs[Keys.SHOW_EN] ?: false,
        showTitle = prefs[Keys.SHOW_TITLE] ?: true,
        languageMode = WidgetLanguageMode.fromKey(prefs[Keys.LANGUAGE_MODE]),
        fontFamily = prefs[Keys.FONT_FAMILY] ?: "Noto Sans Bengali",
        textSizeSp = prefs[Keys.TEXT_SIZE_SP] ?: 14f,
        arabicTextSizeSp = prefs[Keys.ARABIC_TEXT_SIZE_SP] ?: 22f,
        fontWeight = WidgetFontWeight.fromKey(prefs[Keys.FONT_WEIGHT]),
        isItalic = prefs[Keys.IS_ITALIC] ?: false,
        lineSpacingMultiplier = prefs[Keys.LINE_SPACING_MULTIPLIER] ?: 1.32f,
        textAlign = WidgetTextAlign.fromKey(prefs[Keys.TEXT_ALIGN]),
        textColorHex = prefs[Keys.TEXT_COLOR_HEX] ?: 0xFFFFFFFFL,
        backgroundType = WidgetBackgroundType.fromKey(prefs[Keys.BG_TYPE]),
        gradientStartHex = prefs[Keys.GRADIENT_START_HEX] ?: 0xFF123B59L,
        gradientEndHex = prefs[Keys.GRADIENT_END_HEX] ?: 0xFF55536EL,
        solidColorHex = prefs[Keys.SOLID_COLOR_HEX] ?: 0xFF244B68L,
        customImagePath = prefs[Keys.CUSTOM_IMAGE_PATH],
        backgroundAlpha = prefs[Keys.BG_ALPHA] ?: 0.94f,
        cornerRadiusDp = prefs[Keys.CORNER_RADIUS_DP] ?: 22f,
        backgroundMode = BackgroundUpdateMode.fromKey(prefs[Keys.BG_MODE]),
        manualCategory = prefs[Keys.MANUAL_CATEGORY] ?: "Morning",
        refreshIntervalMinutes = (prefs[Keys.REFRESH_INTERVAL_MIN] ?: 20).coerceIn(15, 1440),
        showCountdown = prefs[Keys.SHOW_COUNTDOWN] ?: true,
        activeBackgroundId = prefs[Keys.ACTIVE_BG_ID] ?: "bg_scenic_twilight",
        dynamicBackgroundMode = BackgroundUpdateMode.fromKey(prefs[Keys.DYNAMIC_BG_MODE]),
        autoChangeBackgroundWithDua = prefs[Keys.AUTO_CHANGE_BG_WITH_DUA] ?: true,
    )

    private fun mapSleepSchedule(prefs: Preferences): SleepScheduleConfig = SleepScheduleConfig(
        enabled = prefs[Keys.SLEEP_ENABLED] ?: false,
        startHHmm = prefs[Keys.SLEEP_START_HHMM] ?: "22:30",
        endHHmm = prefs[Keys.SLEEP_END_HHMM] ?: "05:30",
    )

    private fun mapAiManagedMeta(prefs: Preferences): AiManagedSettingsMeta = AiManagedSettingsMeta(
        intervalSetByAi = prefs[Keys.AI_SET_INTERVAL] ?: false,
        sleepSetByAi = prefs[Keys.AI_SET_SLEEP] ?: false,
    )

    private fun mapPersonalContext(prefs: Preferences): PersonalContextConfig = PersonalContextConfig(
        routineNote = prefs[Keys.ROUTINE_NOTE] ?: "",
        preferredSleepHour = prefs[Keys.SLEEP_HOUR] ?: 22,
        preferredWakeHour = prefs[Keys.WAKE_HOUR] ?: 5,
        focusKeywords = prefs[Keys.FOCUS_KEYWORDS] ?: "",
        hasUserConfiguredSleepSchedule = prefs[Keys.HAS_USER_SLEEP_SCHEDULE] ?: false,
    )

    private fun mapAppBehavior(prefs: Preferences): AppBehaviorConfig = AppBehaviorConfig(
        changeDuaOnAppOpen = prefs[Keys.CHANGE_DUA_ON_APP_OPEN] ?: false,
        refreshOnDeviceUnlock = prefs[Keys.REFRESH_ON_DEVICE_UNLOCK] ?: true,
        bedtimeProtectionEnabled = prefs[Keys.BEDTIME_PROTECTION_ENABLED] ?: true,
        bedtimeStartHour = prefs[Keys.BEDTIME_START_HOUR] ?: 22,
        bedtimeStartMinute = prefs[Keys.BEDTIME_START_MINUTE] ?: 0,
        bedtimeEndHour = prefs[Keys.BEDTIME_END_HOUR] ?: 5,
        bedtimeEndMinute = prefs[Keys.BEDTIME_END_MINUTE] ?: 0,
        bedtimeOverrideActive = prefs[Keys.BEDTIME_OVERRIDE_ACTIVE] ?: false,
        bedtimeDuaId = prefs[Keys.BEDTIME_DUA_ID] ?: "bukhari_6324_sleep",
        lastForegroundSessionId = prefs[Keys.LAST_FOREGROUND_SESSION_ID] ?: 0L,
        bedtimeHasCustomSchedule = prefs[Keys.BEDTIME_HAS_CUSTOM_SCHEDULE] ?: false,
    )

    private fun mapAiSettings(prefs: Preferences): AiApiSettings = AiApiSettings(
        protocol = prefs[Keys.AI_PROTOCOL] ?: "OpenAI-Compatible",
        baseUrl = prefs[Keys.AI_BASE_URL] ?: "",
        modelName = prefs[Keys.AI_MODEL_NAME] ?: "",
        encryptedApiKey = prefs[Keys.AI_ENCRYPTED_KEY] ?: "",
        aiEnabled = prefs[Keys.AI_ENABLED] ?: false,
        personalizationEnabled = prefs[Keys.PERSONALIZATION_ENABLED] ?: true,
        lastAiCallTimestamp = prefs[Keys.LAST_AI_CALL_TS] ?: 0L,
        lastAiDuaId = prefs[Keys.LAST_AI_DUA_ID],
        lastAiContextSignature = prefs[Keys.LAST_AI_SIGNATURE] ?: "",
    )

    private fun mapVoiceSettings(prefs: Preferences): VoiceSettings = VoiceSettings(
        reciterId = ReciterOption.byId(prefs[Keys.VOICE_RECITER_ID]).editionId,
        playbackSpeed = VoiceSettings.sanitizeSpeed(prefs[Keys.VOICE_SPEED] ?: 1.0f),
        repeatCount = VoiceSettings.sanitizeRepeat(prefs[Keys.VOICE_REPEAT_COUNT] ?: 1),
        autoPlay = prefs[Keys.VOICE_AUTO_PLAY] ?: false,
        readBengaliMeaning = prefs[Keys.VOICE_READ_BN_MEANING] ?: false,
    )

    private fun mapAiBubbleSettings(prefs: Preferences): AiBubbleSettings = AiBubbleSettings(
        enabled = prefs[Keys.AI_BUBBLE_ENABLED] ?: true,
        edgeRight = prefs[Keys.AI_BUBBLE_EDGE_RIGHT] ?: true,
        yFraction = (prefs[Keys.AI_BUBBLE_Y_FRACTION] ?: 0.72f).coerceIn(0.08f, 0.90f),
    )
}
