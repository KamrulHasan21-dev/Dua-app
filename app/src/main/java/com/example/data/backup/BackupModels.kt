package com.example.data.backup

import com.example.data.local.db.AppUsageEventEntity
import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DuaCategoryEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.local.db.FeedbackEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationHistoryEntity
import com.example.data.local.prefs.AppBehaviorConfig
import com.example.data.local.prefs.PersonalContextConfig
import com.example.data.local.prefs.WidgetConfig
import com.example.ui.theme.AppThemeMode
import kotlinx.serialization.Serializable

const val BACKUP_FORMAT_VERSION = 1

@Serializable
data class BackupManifest(
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
    val appVersionName: String = "1.1.0",
    val createdAtEpochMs: Long,
    val duaCount: Int,
    val backgroundCount: Int,
    val feedbackCount: Int,
    val includesApiKey: Boolean = false,
    val payloadSha256: String,
)

@Serializable
data class BackupAiConfig(
    val protocol: String = "OpenAI-Compatible",
    val baseUrl: String = "",
    val modelName: String = "",
    val aiEnabled: Boolean = false,
    val personalizationEnabled: Boolean = true,
    /**
     * Excluded (null) by default unless the user explicitly opts in during export.
     */
    val apiKeyPlaintext: String? = null,
)

@Serializable
data class BackupAssetBlob(
    val backgroundId: String,
    val fileName: String,
    val base64Bytes: String,
)

@Serializable
data class BackupPayload(
    val schemaVersion: Int = BACKUP_FORMAT_VERSION,
    val themeMode: String = AppThemeMode.SYSTEM.key,
    val activeDuaId: String? = null,
    val manualPinnedDuaId: String? = null,
    val activeReason: String = "",
    val activeSource: String = "LOCAL",
    val widgetConfig: WidgetConfig = WidgetConfig(),
    val personalContext: PersonalContextConfig = PersonalContextConfig(),
    val appBehavior: AppBehaviorConfig = AppBehaviorConfig(),
    val aiConfig: BackupAiConfig = BackupAiConfig(),
    val duas: List<DuaEntity> = emptyList(),
    val backgrounds: List<BackgroundItemEntity> = emptyList(),
    val cachedAssets: List<BackupAssetBlob> = emptyList(),
    val feedbackHistory: List<FeedbackEntity> = emptyList(),
    val recommendationHistory: List<RecommendationHistoryEntity> = emptyList(),
    val preferenceProfiles: List<PreferenceProfileEntity> = emptyList(),
    val usageEvents: List<AppUsageEventEntity> = emptyList(),
    val syncSources: List<DuaSyncSourceEntity> = emptyList(),
    val ummahCategories: List<DuaCategoryEntity> = emptyList(),
)

@Serializable
data class EncryptedBackupEnvelope(
    val magic: String = "ADAPTIVE_DUA_BAK",
    val formatVersion: Int = BACKUP_FORMAT_VERSION,
    val kdfAlgorithm: String = "PBKDF2WithHmacSHA256",
    val kdfIterations: Int = 120_000,
    val cipherAlgorithm: String = "AES/GCM/NoPadding",
    val saltBase64: String,
    val ivBase64: String,
    val cipherTextBase64: String,
    val manifest: BackupManifest,
)

enum class RestoreConflictStrategy(val labelBn: String, val descriptionBn: String) {
    MERGE(
        labelBn = "একীভূত করুন (Merge)",
        descriptionBn = "বিদ্যমান দোয়া ও ব্যাকগ্রাউন্ড বজায় রেখে নতুন ও ব্যাকআপ তথ্য যোগ করবে",
    ),
    REPLACE_ALL(
        labelBn = "সম্পূর্ণ প্রতিস্থাপন (Replace All)",
        descriptionBn = "বর্তমান ডেটা মুছে ব্যাকআপ ফাইল থেকে সম্পূর্ণভাবে পুনরুদ্ধার করবে",
    ),
}

sealed class BackupValidationResult {
    data class Valid(
        val manifest: BackupManifest,
        val payload: BackupPayload,
        val matchingExistingDuas: Int,
        val newDuasCount: Int,
    ) : BackupValidationResult()

    data class Invalid(val errorMessage: String) : BackupValidationResult()
}

sealed class BackupExportResult {
    data class Success(val archiveBytes: ByteArray, val manifest: BackupManifest) : BackupExportResult()
    data class Error(val message: String) : BackupExportResult()
}

sealed class BackupRestoreResult {
    data class Success(val restoredDuas: Int, val restoredBackgrounds: Int) : BackupRestoreResult()
    data class Error(val message: String) : BackupRestoreResult()
}
