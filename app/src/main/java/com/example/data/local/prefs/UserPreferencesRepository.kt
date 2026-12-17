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
        val ACTIVE_DUA_ID = stringPreferencesKey("active_dua_id")
        val MANUAL_PINNED_DUA_ID = stringPreferencesKey("manual_pinned_dua_id")
        val ACTIVE_REASON = stringPreferencesKey("active_reason")
        val ACTIVE_SOURCE = stringPreferencesKey("active_source")
        val WIDGET_REVISION = longPreferencesKey("widget_revision")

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
        val TEXT_ALIGN = stringPreferencesKey("w_text_align")
        val TEXT_COLOR_HEX = longPreferencesKey("w_text_color_hex")
        val BG_TYPE = stringPreferencesKey("w_bg_type")
        val GRADIENT_START_HEX = longPreferencesKey("w_grad_start_hex")
        val GRADIENT_END_HEX = longPreferencesKey("w_grad_end_hex")
        val SOLID_COLOR_HEX = longPreferencesKey("w_solid_color_hex")
        val CUSTOM_IMAGE_PATH = stringPreferencesKey("w_custom_image_path")
        val BG_ALPHA = floatPreferencesKey("w_bg_alpha")
        val CORNER_RADIUS_DP = floatPreferencesKey("w_corner_radius_dp")
        val SIZE_PRESET = stringPreferencesKey("w_size_preset")
        val BG_MODE = stringPreferencesKey("w_bg_mode")
        val MANUAL_CATEGORY = stringPreferencesKey("w_manual_category")
        val REFRESH_INTERVAL_MIN = intPreferencesKey("w_refresh_interval_min")

        // Personal context
        val ROUTINE_NOTE = stringPreferencesKey("ctx_routine_note")
        val SLEEP_HOUR = intPreferencesKey("ctx_sleep_hour")
        val WAKE_HOUR = intPreferencesKey("ctx_wake_hour")
        val FOCUS_KEYWORDS = stringPreferencesKey("ctx_focus_keywords")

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

    val widgetRevision: Flow<Long> = context.adaptiveDuaDataStore.data.map { prefs ->
        prefs[Keys.WIDGET_REVISION] ?: 0L
    }

    suspend fun isSeedInitialized(): Boolean =
        context.adaptiveDuaDataStore.data.first()[Keys.SEED_INITIALIZED] ?: false

    suspend fun markSeedInitialized(initialized: Boolean = true) {
        context.adaptiveDuaDataStore.edit { it[Keys.SEED_INITIALIZED] = initialized }
    }

    suspend fun getWidgetConfigSnapshot(): WidgetConfig =
        mapWidgetConfig(context.adaptiveDuaDataStore.data.first())

    suspend fun getPersonalContextSnapshot(): PersonalContextConfig =
        mapPersonalContext(context.adaptiveDuaDataStore.data.first())

    suspend fun getAiSettingsSnapshot(): AiApiSettings =
        mapAiSettings(context.adaptiveDuaDataStore.data.first())

    suspend fun getManualPinnedDuaIdSnapshot(): String? =
        context.adaptiveDuaDataStore.data.first()[Keys.MANUAL_PINNED_DUA_ID]

    suspend fun getActiveDuaIdSnapshot(): String? =
        context.adaptiveDuaDataStore.data.first()[Keys.ACTIVE_DUA_ID]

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
            prefs[Keys.SIZE_PRESET] = config.sizePreset.key
            prefs[Keys.BG_MODE] = config.backgroundMode.key
            prefs[Keys.MANUAL_CATEGORY] = config.manualCategory
            prefs[Keys.REFRESH_INTERVAL_MIN] = config.refreshIntervalMinutes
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
        }
    }

    suspend fun clearPersonalContext() {
        context.adaptiveDuaDataStore.edit { prefs ->
            prefs.remove(Keys.ROUTINE_NOTE)
            prefs.remove(Keys.SLEEP_HOUR)
            prefs.remove(Keys.WAKE_HOUR)
            prefs.remove(Keys.FOCUS_KEYWORDS)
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
        textAlign = WidgetTextAlign.fromKey(prefs[Keys.TEXT_ALIGN]),
        textColorHex = prefs[Keys.TEXT_COLOR_HEX] ?: 0xFFFFFFFFL,
        backgroundType = WidgetBackgroundType.fromKey(prefs[Keys.BG_TYPE]),
        gradientStartHex = prefs[Keys.GRADIENT_START_HEX] ?: 0xFF123B59L,
        gradientEndHex = prefs[Keys.GRADIENT_END_HEX] ?: 0xFF55536EL,
        solidColorHex = prefs[Keys.SOLID_COLOR_HEX] ?: 0xFF244B68L,
        customImagePath = prefs[Keys.CUSTOM_IMAGE_PATH],
        backgroundAlpha = prefs[Keys.BG_ALPHA] ?: 0.94f,
        cornerRadiusDp = prefs[Keys.CORNER_RADIUS_DP] ?: 22f,
        sizePreset = WidgetSizePreset.fromKey(prefs[Keys.SIZE_PRESET]),
        backgroundMode = BackgroundUpdateMode.fromKey(prefs[Keys.BG_MODE]),
        manualCategory = prefs[Keys.MANUAL_CATEGORY] ?: "Morning",
        refreshIntervalMinutes = prefs[Keys.REFRESH_INTERVAL_MIN] ?: 60,
    )

    private fun mapPersonalContext(prefs: Preferences): PersonalContextConfig = PersonalContextConfig(
        routineNote = prefs[Keys.ROUTINE_NOTE] ?: "",
        preferredSleepHour = prefs[Keys.SLEEP_HOUR] ?: 22,
        preferredWakeHour = prefs[Keys.WAKE_HOUR] ?: 5,
        focusKeywords = prefs[Keys.FOCUS_KEYWORDS] ?: "",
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
}
