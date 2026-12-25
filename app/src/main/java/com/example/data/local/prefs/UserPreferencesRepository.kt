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
        val ACCENT_COLOR = stringPreferencesKey("accent_color")
        val APP_FONT_SCALE = floatPreferencesKey("app_font_scale")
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
        val VOICE_USE_AI_FALLBACK = booleanPreferencesKey("voice_use_ai_fallback")
        val VOICE_AI_NOTE_SEEN = booleanPreferencesKey("voice_ai_note_seen")
        val QURAN_WITH_BENGALI = booleanPreferencesKey("quran_with_bengali")
        val QURAN_RECITER = stringPreferencesKey("quran_reciter")
        val BENGALI_TRANSLATOR_ID = stringPreferencesKey("bengali_translator_id")
        val BENGALI_VOICE_SPEED = floatPreferencesKey("bengali_voice_speed")
        val GAP_BETWEEN_ARABIC_AND_BENGALI_MS = longPreferencesKey("gap_between_arabic_and_bengali_ms")
        val QURAN_BN_TTS_HINT_SEEN = booleanPreferencesKey("quran_bn_tts_hint_seen")
        val HOSTED_BN_AUDIO_BASE_URL = stringPreferencesKey("hosted_bn_audio_base_url")
        val QURAN_AI_VOICE_ENABLED = booleanPreferencesKey("quran_ai_voice_enabled")
        val MP3QURAN_FULL_SURAH_MODE = booleanPreferencesKey("mp3quran_full_surah_mode")
        val MP3QURAN_RECITER_ID = stringPreferencesKey("mp3quran_reciter_id")

        // Cloud Bengali neural voice (Azure Speech REST, encrypted key)
        val BN_CLOUD_ENCRYPTED_KEY = stringPreferencesKey("bn_cloud_encrypted_key")
        val BN_CLOUD_REGION = stringPreferencesKey("bn_cloud_region")
        val BN_CLOUD_VOICE_NAME = stringPreferencesKey("bn_cloud_voice_name")
        val BN_CLOUD_MONTHLY_CHARS = longPreferencesKey("bn_cloud_monthly_chars")
        val BN_CLOUD_USAGE_MONTH = stringPreferencesKey("bn_cloud_usage_month")

        // Floating AI bubble & player bubble settings
        val AI_BUBBLE_ENABLED = booleanPreferencesKey("ai_bubble_enabled")
        val AI_BUBBLE_EDGE_RIGHT = booleanPreferencesKey("ai_bubble_edge_right")
        val AI_BUBBLE_Y_FRACTION = floatPreferencesKey("ai_bubble_y_fraction")
        val PLAYER_BUBBLE_EDGE_RIGHT = booleanPreferencesKey("player_bubble_edge_right")
        val PLAYER_BUBBLE_Y_FRACTION = floatPreferencesKey("player_bubble_y_fraction")

        // Quran reader settings & last read
        val QURAN_SHOW_BENGALI = booleanPreferencesKey("q_show_bengali")
        val QURAN_SHOW_ENGLISH = booleanPreferencesKey("q_show_english")
        val QURAN_ARABIC_FONT_SP = floatPreferencesKey("q_arabic_font_sp")
        val QURAN_TRANS_FONT_SP = floatPreferencesKey("q_trans_font_sp")
        val QURAN_REPEAT_MODE = stringPreferencesKey("q_repeat_mode")
        val QURAN_LAST_READ_SURAH = intPreferencesKey("q_last_read_surah")
        val QURAN_LAST_READ_AYAH = intPreferencesKey("q_last_read_ayah")
        val QURAN_LAST_READ_NAME_BN = stringPreferencesKey("q_last_read_name_bn")
        val QURAN_LAST_READ_AT = longPreferencesKey("q_last_read_at")

        // Sleep timer default, last chosen option, and active persisted snapshot
        val SLEEP_TIMER_DEFAULT_KEY = stringPreferencesKey("q_sleep_timer_default_key")
        val SLEEP_TIMER_LAST_CHOSEN_KEY = stringPreferencesKey("q_sleep_timer_last_chosen_key")
        val SLEEP_TIMER_ACTIVE_KEY = stringPreferencesKey("q_sleep_timer_active_key")
        val SLEEP_TIMER_ACTIVE_END_MS = longPreferencesKey("q_sleep_timer_active_end_ms")
        val SLEEP_TIMER_PAUSED_REM_MS = longPreferencesKey("q_sleep_timer_paused_rem_ms")
        val SLEEP_TIMER_SURAHS_REM = intPreferencesKey("q_sleep_timer_surahs_rem")
        val SLEEP_TIMER_TARGET_SURAH = intPreferencesKey("q_sleep_timer_target_surah")
    }

    val themeMode: Flow<AppThemeMode> = context.adaptiveDuaDataStore.data.map { prefs ->
        AppThemeMode.fromKey(prefs[Keys.THEME_MODE])
    }

    val accentColor: Flow<com.example.ui.theme.AppAccentColor> = context.adaptiveDuaDataStore.data.map { prefs ->
        com.example.ui.theme.AppAccentColor.fromKey(prefs[Keys.ACCENT_COLOR])
    }

    val appFontScale: Flow<Float> = context.adaptiveDuaDataStore.data.map { prefs ->
        (prefs[Keys.APP_FONT_SCALE] ?: 1.0f).coerceIn(0.85f, 1.35f)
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

    val bengaliCloudVoiceSettings: Flow<BengaliCloudVoiceSettings> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapBengaliCloudVoiceSettings(prefs)
    }

    val aiBubbleSettings: Flow<AiBubbleSettings> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapAiBubbleSettings(prefs)
    }

    val playerBubbleSettings: Flow<PlayerBubbleSettings> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapPlayerBubbleSettings(prefs)
    }

    val quranReaderSettings: Flow<QuranReaderSettings> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapQuranReaderSettings(prefs)
    }

    val quranLastRead: Flow<QuranLastRead> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapQuranLastRead(prefs)
    }

    val sleepTimerDefaultKey: Flow<String> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.SLEEP_TIMER_DEFAULT_KEY] ?: "OFF"
    }

    val sleepTimerLastChosenKey: Flow<String> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.SLEEP_TIMER_LAST_CHOSEN_KEY] ?: (prefs[Keys.SLEEP_TIMER_DEFAULT_KEY] ?: "OFF")
    }

    val activeSleepTimer: Flow<SleepTimerPersistedState> = context.adaptiveDuaDataStore.data.map { prefs ->
        mapSleepTimerPersisted(prefs)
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

    suspend fun getBengaliCloudVoiceSettingsSnapshot(): BengaliCloudVoiceSettings =
        mapBengaliCloudVoiceSettings(context.adaptiveDuaDataStore.data.first())

    suspend fun getAiBubbleSettingsSnapshot(): AiBubbleSettings =
        mapAiBubbleSettings(context.adaptiveDuaDataStore.data.first())

    suspend fun saveVoiceSettings(settings: VoiceSettings) {
        val safeReciter = ReciterOption.byId(settings.quranReciter.ifBlank { settings.reciterId }).editionId
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.VOICE_RECITER_ID] = ReciterOption.byId(settings.reciterId).editionId
            prefs[Keys.VOICE_SPEED] = VoiceSettings.sanitizeSpeed(settings.playbackSpeed)
            prefs[Keys.VOICE_REPEAT_COUNT] = VoiceSettings.sanitizeRepeat(settings.repeatCount)
            prefs[Keys.VOICE_AUTO_PLAY] = settings.autoPlay
            prefs[Keys.VOICE_READ_BN_MEANING] = settings.readBengaliMeaning
            prefs[Keys.VOICE_USE_AI_FALLBACK] = settings.useAiVoiceFallback
            prefs[Keys.VOICE_AI_NOTE_SEEN] = settings.aiVoiceNoteSeen
            prefs[Keys.QURAN_WITH_BENGALI] = settings.quranWithBengali
            prefs[Keys.QURAN_RECITER] = safeReciter
            prefs[Keys.BENGALI_TRANSLATOR_ID] = settings.bengaliTranslatorId.ifBlank { BengaliTranslatorOption.DEFAULT_ID }
            prefs[Keys.BENGALI_VOICE_SPEED] = VoiceSettings.sanitizeBengaliSpeed(settings.bengaliVoiceSpeed)
            prefs[Keys.GAP_BETWEEN_ARABIC_AND_BENGALI_MS] =
                VoiceSettings.sanitizeGapMs(settings.gapBetweenArabicAndBengaliMs)
            prefs[Keys.QURAN_BN_TTS_HINT_SEEN] = settings.quranBnTtsHintSeen
            prefs[Keys.HOSTED_BN_AUDIO_BASE_URL] = settings.hostedBengaliAudioBaseUrl.trim().trimEnd('/')
            prefs[Keys.QURAN_AI_VOICE_ENABLED] = settings.quranAiVoiceEnabled
            prefs[Keys.MP3QURAN_FULL_SURAH_MODE] = settings.mp3QuranFullSurahMode
            prefs[Keys.MP3QURAN_RECITER_ID] = settings.mp3QuranReciterId.trim()
        }
    }

    suspend fun saveAiVoiceNoteSeen(seen: Boolean = true) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.VOICE_AI_NOTE_SEEN] = seen
        }
    }

    suspend fun saveQuranBnTtsHintSeen(seen: Boolean = true) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.QURAN_BN_TTS_HINT_SEEN] = seen
        }
    }

    suspend fun saveBengaliCloudVoiceConfig(
        rawApiKey: String?,
        region: String,
        voiceName: String,
    ) {
        val safeRegion = BengaliCloudVoiceSettings.sanitizeRegion(region)
            .ifBlank { BengaliCloudVoiceSettings.DEFAULT_REGION }
        val safeVoice = voiceName.trim().ifBlank { BengaliCloudVoiceOption.DEFAULT_VOICE }
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.BN_CLOUD_REGION] = safeRegion
            prefs[Keys.BN_CLOUD_VOICE_NAME] = safeVoice
            if (rawApiKey != null && rawApiKey.isNotBlank()) {
                prefs[Keys.BN_CLOUD_ENCRYPTED_KEY] = secretCrypto.encrypt(rawApiKey.trim())
            }
        }
    }

    suspend fun clearBengaliCloudVoiceKey() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs.remove(Keys.BN_CLOUD_ENCRYPTED_KEY)
        }
    }

    suspend fun recordBengaliCloudVoiceChars(chars: Long, monthKey: String) {
        if (chars <= 0L) return
        context.adaptiveDuaDataStore.edit { prefs ->
            val storedMonth = prefs[Keys.BN_CLOUD_USAGE_MONTH].orEmpty()
            val prev = if (storedMonth == monthKey) (prefs[Keys.BN_CLOUD_MONTHLY_CHARS] ?: 0L) else 0L
            prefs[Keys.BN_CLOUD_USAGE_MONTH] = monthKey
            prefs[Keys.BN_CLOUD_MONTHLY_CHARS] = prev + chars
        }
    }

    suspend fun resetBengaliCloudVoiceUsage(monthKey: String) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.BN_CLOUD_USAGE_MONTH] = monthKey
            prefs[Keys.BN_CLOUD_MONTHLY_CHARS] = 0L
        }
    }

    fun decryptBengaliCloudVoiceKey(settings: BengaliCloudVoiceSettings): String =
        if (settings.encryptedApiKey.isBlank()) "" else runCatching {
            secretCrypto.decrypt(settings.encryptedApiKey)
        }.getOrDefault("")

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

    suspend fun savePlayerBubblePosition(edgeRight: Boolean, yFraction: Float) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.PLAYER_BUBBLE_EDGE_RIGHT] = edgeRight
            prefs[Keys.PLAYER_BUBBLE_Y_FRACTION] = yFraction.coerceIn(0.08f, 0.90f)
        }
    }

    suspend fun getQuranReaderSettingsSnapshot(): QuranReaderSettings =
        mapQuranReaderSettings(context.adaptiveDuaDataStore.data.first())

    suspend fun saveQuranReaderSettings(settings: QuranReaderSettings) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.QURAN_SHOW_BENGALI] = settings.showBengali
            prefs[Keys.QURAN_SHOW_ENGLISH] = settings.showEnglish
            prefs[Keys.QURAN_ARABIC_FONT_SP] = settings.arabicFontSizeSp.coerceIn(18f, 40f)
            prefs[Keys.QURAN_TRANS_FONT_SP] = settings.translationFontSizeSp.coerceIn(12f, 24f)
            prefs[Keys.QURAN_REPEAT_MODE] = settings.repeatMode.key
        }
    }

    suspend fun getQuranLastReadSnapshot(): QuranLastRead =
        mapQuranLastRead(context.adaptiveDuaDataStore.data.first())

    suspend fun saveQuranLastRead(surahNumber: Int, ayahNumber: Int, surahNameBn: String, updatedAt: Long = System.currentTimeMillis()) {
        if (surahNumber !in 1..114 || ayahNumber < 1) return
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.QURAN_LAST_READ_SURAH] = surahNumber
            prefs[Keys.QURAN_LAST_READ_AYAH] = ayahNumber
            prefs[Keys.QURAN_LAST_READ_NAME_BN] = surahNameBn
            prefs[Keys.QURAN_LAST_READ_AT] = updatedAt
        }
    }

    suspend fun getSleepTimerDefaultKeySnapshot(): String =
        context.adaptiveDuaDataStore.data.first()[Keys.SLEEP_TIMER_DEFAULT_KEY] ?: "OFF"

    suspend fun saveSleepTimerDefaultKey(key: String) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.SLEEP_TIMER_DEFAULT_KEY] = key
        }
    }

    suspend fun saveSleepTimerLastChosenKey(key: String) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.SLEEP_TIMER_LAST_CHOSEN_KEY] = key
        }
    }

    suspend fun getActiveSleepTimerSnapshot(): SleepTimerPersistedState =
        mapSleepTimerPersisted(context.adaptiveDuaDataStore.data.first())

    suspend fun saveActiveSleepTimer(state: SleepTimerPersistedState) {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs[Keys.SLEEP_TIMER_ACTIVE_KEY] = state.optionKey
            prefs[Keys.SLEEP_TIMER_ACTIVE_END_MS] = state.endTimeEpochMs
            prefs[Keys.SLEEP_TIMER_PAUSED_REM_MS] = state.pausedRemainingMs
            prefs[Keys.SLEEP_TIMER_SURAHS_REM] = state.surahsRemaining
            prefs[Keys.SLEEP_TIMER_TARGET_SURAH] = state.targetSurahNumber
        }
    }

    suspend fun clearActiveSleepTimer() {
        saveActiveSleepTimer(SleepTimerPersistedState())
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
            prefs[Keys.REFRESH_INTERVAL_MIN] = safe
            // RotationScheduler.apply enqueues UPDATE starting from now, so mirror that in nextRotationAt.
            prefs[Keys.NEXT_ROTATION_AT] = now + safe * 60_000L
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

    suspend fun saveAccentColor(color: com.example.ui.theme.AppAccentColor) {
        context.adaptiveDuaDataStore.edit { it[Keys.ACCENT_COLOR] = color.key }
    }

    suspend fun saveAppFontScale(scale: Float) {
        context.adaptiveDuaDataStore.edit { it[Keys.APP_FONT_SCALE] = scale.coerceIn(0.85f, 1.35f) }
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
        val now = System.currentTimeMillis()
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs.remove(Keys.MANUAL_PINNED_DUA_ID)
            val interval = (prefs[Keys.REFRESH_INTERVAL_MIN] ?: 20).coerceIn(15, 1440)
            val existingNext = prefs[Keys.NEXT_ROTATION_AT] ?: 0L
            if (existingNext <= now) {
                prefs[Keys.NEXT_ROTATION_AT] = now + interval * 60_000L
            }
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

    private fun mapVoiceSettings(prefs: Preferences): VoiceSettings {
        val defaultReciter = ReciterOption.byId(prefs[Keys.VOICE_RECITER_ID]).editionId
        val quranReciter = ReciterOption.byId(prefs[Keys.QURAN_RECITER] ?: defaultReciter).editionId
        return VoiceSettings(
            reciterId = defaultReciter,
            playbackSpeed = VoiceSettings.sanitizeSpeed(prefs[Keys.VOICE_SPEED] ?: 1.0f),
            repeatCount = VoiceSettings.sanitizeRepeat(prefs[Keys.VOICE_REPEAT_COUNT] ?: 1),
            autoPlay = prefs[Keys.VOICE_AUTO_PLAY] ?: false,
            readBengaliMeaning = prefs[Keys.VOICE_READ_BN_MEANING] ?: false,
            useAiVoiceFallback = prefs[Keys.VOICE_USE_AI_FALLBACK] ?: true,
            aiVoiceNoteSeen = prefs[Keys.VOICE_AI_NOTE_SEEN] ?: false,
            quranWithBengali = prefs[Keys.QURAN_WITH_BENGALI] ?: false,
            quranReciter = quranReciter,
            bengaliTranslatorId = prefs[Keys.BENGALI_TRANSLATOR_ID]?.takeIf { it.isNotBlank() }
                ?: BengaliTranslatorOption.DEFAULT_ID,
            bengaliVoiceSpeed = VoiceSettings.sanitizeBengaliSpeed(prefs[Keys.BENGALI_VOICE_SPEED] ?: 1.0f),
            gapBetweenArabicAndBengaliMs = VoiceSettings.sanitizeGapMs(
                prefs[Keys.GAP_BETWEEN_ARABIC_AND_BENGALI_MS] ?: VoiceSettings.DEFAULT_GAP_MS,
            ),
            quranBnTtsHintSeen = prefs[Keys.QURAN_BN_TTS_HINT_SEEN] ?: false,
            hostedBengaliAudioBaseUrl = prefs[Keys.HOSTED_BN_AUDIO_BASE_URL].orEmpty(),
            quranAiVoiceEnabled = prefs[Keys.QURAN_AI_VOICE_ENABLED] ?: false,
            mp3QuranFullSurahMode = prefs[Keys.MP3QURAN_FULL_SURAH_MODE] ?: false,
            mp3QuranReciterId = prefs[Keys.MP3QURAN_RECITER_ID].orEmpty(),
        )
    }

    private fun mapBengaliCloudVoiceSettings(prefs: Preferences): BengaliCloudVoiceSettings {
        val region = BengaliCloudVoiceSettings.sanitizeRegion(prefs[Keys.BN_CLOUD_REGION])
            .ifBlank { BengaliCloudVoiceSettings.DEFAULT_REGION }
        val voice = prefs[Keys.BN_CLOUD_VOICE_NAME]?.takeIf { it.isNotBlank() }
            ?: BengaliCloudVoiceOption.DEFAULT_VOICE
        val month = prefs[Keys.BN_CLOUD_USAGE_MONTH].orEmpty()
        val chars = prefs[Keys.BN_CLOUD_MONTHLY_CHARS] ?: 0L
        return BengaliCloudVoiceSettings(
            encryptedApiKey = prefs[Keys.BN_CLOUD_ENCRYPTED_KEY].orEmpty(),
            region = region,
            voiceName = voice,
            monthlyCharsUsed = chars,
            monthlyUsageMonthKey = month,
        )
    }

    private fun mapAiBubbleSettings(prefs: Preferences): AiBubbleSettings = AiBubbleSettings(
        enabled = prefs[Keys.AI_BUBBLE_ENABLED] ?: true,
        edgeRight = prefs[Keys.AI_BUBBLE_EDGE_RIGHT] ?: true,
        yFraction = (prefs[Keys.AI_BUBBLE_Y_FRACTION] ?: 0.72f).coerceIn(0.08f, 0.90f),
    )

    private fun mapPlayerBubbleSettings(prefs: Preferences): PlayerBubbleSettings = PlayerBubbleSettings(
        edgeRight = prefs[Keys.PLAYER_BUBBLE_EDGE_RIGHT] ?: false,
        yFraction = (prefs[Keys.PLAYER_BUBBLE_Y_FRACTION] ?: 0.72f).coerceIn(0.08f, 0.90f),
    )

    private fun mapQuranReaderSettings(prefs: Preferences): QuranReaderSettings = QuranReaderSettings(
        showBengali = prefs[Keys.QURAN_SHOW_BENGALI] ?: true,
        showEnglish = prefs[Keys.QURAN_SHOW_ENGLISH] ?: false,
        arabicFontSizeSp = (prefs[Keys.QURAN_ARABIC_FONT_SP] ?: 24f).coerceIn(18f, 40f),
        translationFontSizeSp = (prefs[Keys.QURAN_TRANS_FONT_SP] ?: 15f).coerceIn(12f, 24f),
        repeatMode = QuranRepeatMode.fromKey(prefs[Keys.QURAN_REPEAT_MODE]),
    )

    private fun mapQuranLastRead(prefs: Preferences): QuranLastRead = QuranLastRead(
        surahNumber = prefs[Keys.QURAN_LAST_READ_SURAH] ?: 0,
        ayahNumber = (prefs[Keys.QURAN_LAST_READ_AYAH] ?: 1).coerceAtLeast(1),
        surahNameBn = prefs[Keys.QURAN_LAST_READ_NAME_BN] ?: "",
        updatedAt = prefs[Keys.QURAN_LAST_READ_AT] ?: 0L,
    )

    private fun mapSleepTimerPersisted(prefs: Preferences): SleepTimerPersistedState = SleepTimerPersistedState(
        optionKey = prefs[Keys.SLEEP_TIMER_ACTIVE_KEY] ?: "OFF",
        endTimeEpochMs = prefs[Keys.SLEEP_TIMER_ACTIVE_END_MS] ?: 0L,
        pausedRemainingMs = prefs[Keys.SLEEP_TIMER_PAUSED_REM_MS] ?: 0L,
        surahsRemaining = prefs[Keys.SLEEP_TIMER_SURAHS_REM] ?: 0,
        targetSurahNumber = prefs[Keys.SLEEP_TIMER_TARGET_SURAH] ?: 0,
    )
}
