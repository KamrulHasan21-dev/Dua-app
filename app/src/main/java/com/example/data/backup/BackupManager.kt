package com.example.data.backup

import android.content.Context
import androidx.room.withTransaction
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.ui.theme.AppThemeMode
import com.example.widget.WidgetUpdater
import com.example.worker.WidgetRefreshScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable, zero-dependency Base64 helper (works identically on API 24+ and JVM tests).
 */
internal object PureBase64 {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private val DECODE_TABLE = IntArray(256) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
    }

    fun encode(data: ByteArray): String {
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else -1

            sb.append(ALPHABET[b0 shr 2])
            sb.append(ALPHABET[((b0 and 0x03) shl 4) or (if (b1 >= 0) (b1 shr 4) else 0)])
            sb.append(if (b1 >= 0) ALPHABET[((b1 and 0x0F) shl 2) or (if (b2 >= 0) (b2 shr 6) else 0)] else '=')
            sb.append(if (b2 >= 0) ALPHABET[b2 and 0x3F] else '=')
            i += 3
        }
        return sb.toString()
    }

    fun decode(input: String): ByteArray {
        val clean = input.trim().filter { !it.isWhitespace() }
        require(clean.length % 4 == 0) { "Invalid Base64 length" }
        if (clean.isEmpty()) return ByteArray(0)

        val padding = clean.takeLastWhile { it == '=' }.length
        val out = ByteArray((clean.length / 4) * 3 - padding)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = decodeChar(clean[i])
            val c1 = decodeChar(clean[i + 1])
            val c2 = if (clean[i + 2] == '=') 0 else decodeChar(clean[i + 2])
            val c3 = if (clean[i + 3] == '=') 0 else decodeChar(clean[i + 3])

            val triple = (c0 shl 18) or (c1 shl 12) or (c2 shl 6) or c3
            out[outIdx++] = ((triple shr 16) and 0xFF).toByte()
            if (clean[i + 2] != '=' && outIdx < out.size) {
                out[outIdx++] = ((triple shr 8) and 0xFF).toByte()
            }
            if (clean[i + 3] != '=' && outIdx < out.size) {
                out[outIdx++] = (triple and 0xFF).toByte()
            }
            i += 4
        }
        return out
    }

    private fun decodeChar(ch: Char): Int {
        val code = ch.code
        val v = if (code < 256) DECODE_TABLE[code] else -1
        require(v >= 0) { "Invalid Base64 char" }
        return v
    }
}

/**
 * Creates, validates, and restores encrypted `.adbak` full-application backups.
 * - Uses PBKDF2WithHmacSHA256 + AES-256-GCM + SHA-256 manifest verification.
 * - Excludes API keys by default unless user explicitly opts in.
 * - Never uploads backups automatically.
 */
class BackupManager(
    private val context: Context,
    private val database: AdaptiveDuaDatabase,
    private val prefsRepo: UserPreferencesRepository,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun createEncryptedBackup(
        passphrase: String,
        includeApiKey: Boolean = false,
        appVersionName: String = "1.1.0",
    ): BackupExportResult = withContext(Dispatchers.IO) {
        if (passphrase.length < 6) {
            return@withContext BackupExportResult.Error("সুরক্ষিত ব্যাকআপের জন্য কমপক্ষে ৬ অক্ষরের পাসফ্রেজ দিন।")
        }

        try {
            val duaDao = database.duaDao()
            val feedbackDao = database.feedbackDao()
            val backgroundDao = database.backgroundDao()
            val usageSyncDao = database.usageAndSyncDao()

            val duas = duaDao.getAllCatalogDuas()
            val backgrounds = backgroundDao.getAllBackgrounds()
            val feedbackHistory = feedbackDao.getAllFeedback()
            val recommendationHistory = feedbackDao.getAllHistory()
            val preferenceProfiles = feedbackDao.getPreferenceProfiles()
            val usageEvents = usageSyncDao.getAllUsageEvents()
            val syncSources = usageSyncDao.getAllSyncSources()
            val ummahCategories = usageSyncDao.getAllSyncedCategories()

            val themeMode = prefsRepo.getThemeModeSnapshot()
            val widgetConfig = prefsRepo.getWidgetConfigSnapshot()
            val personalCtx = prefsRepo.getPersonalContextSnapshot()
            val appBehavior = prefsRepo.getAppBehaviorSnapshot()
            val aiSettings = prefsRepo.getAiSettingsSnapshot()
            val activeDuaId = prefsRepo.getActiveDuaIdSnapshot()
            val manualPinnedDuaId = prefsRepo.getManualPinnedDuaIdSnapshot()
            val activeReason = prefsRepo.getActiveReasonSnapshot()
            val activeSource = prefsRepo.getActiveSourceSnapshot()

            val cachedAssets = backgrounds.mapNotNull { bg ->
                val path = bg.localCachePath?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val file = File(path)
                if (!file.exists() || !file.isFile || file.length() > MAX_EMBEDDED_ASSET_BYTES) {
                    return@mapNotNull null
                }
                BackupAssetBlob(
                    backgroundId = bg.id,
                    fileName = file.name,
                    base64Bytes = PureBase64.encode(file.readBytes()),
                )
            }

            val exportedApiKey = if (includeApiKey && aiSettings.encryptedApiKey.isNotBlank()) {
                prefsRepo.decryptApiKey(aiSettings).ifBlank { null }
            } else {
                null
            }

            val payload = BackupPayload(
                schemaVersion = BACKUP_FORMAT_VERSION,
                themeMode = themeMode.key,
                activeDuaId = activeDuaId,
                manualPinnedDuaId = manualPinnedDuaId,
                activeReason = activeReason,
                activeSource = activeSource,
                widgetConfig = widgetConfig,
                personalContext = personalCtx,
                appBehavior = appBehavior,
                aiConfig = BackupAiConfig(
                    protocol = aiSettings.protocol,
                    baseUrl = aiSettings.baseUrl,
                    modelName = aiSettings.modelName,
                    aiEnabled = aiSettings.aiEnabled,
                    personalizationEnabled = aiSettings.personalizationEnabled,
                    apiKeyPlaintext = exportedApiKey,
                ),
                duas = duas,
                backgrounds = backgrounds,
                cachedAssets = cachedAssets,
                feedbackHistory = feedbackHistory,
                recommendationHistory = recommendationHistory,
                preferenceProfiles = preferenceProfiles,
                usageEvents = usageEvents,
                syncSources = syncSources,
                ummahCategories = ummahCategories,
            )

            val payloadBytes = json.encodeToString(BackupPayload.serializer(), payload)
                .toByteArray(StandardCharsets.UTF_8)
            val payloadHash = sha256Hex(payloadBytes)

            val random = SecureRandom()
            val salt = ByteArray(16).apply { random.nextBytes(this) }
            val iv = ByteArray(12).apply { random.nextBytes(this) }
            val aesKey = deriveAesKey(passphrase, salt, KDF_ITERATIONS)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, aesKey, GCMParameterSpec(128, iv))
            val cipherBytes = cipher.doFinal(payloadBytes)

            val manifest = BackupManifest(
                formatVersion = BACKUP_FORMAT_VERSION,
                appVersionName = appVersionName,
                createdAtEpochMs = System.currentTimeMillis(),
                duaCount = duas.size,
                backgroundCount = backgrounds.size,
                feedbackCount = feedbackHistory.size,
                includesApiKey = exportedApiKey != null,
                payloadSha256 = payloadHash,
            )

            val envelope = EncryptedBackupEnvelope(
                formatVersion = BACKUP_FORMAT_VERSION,
                kdfIterations = KDF_ITERATIONS,
                saltBase64 = PureBase64.encode(salt),
                ivBase64 = PureBase64.encode(iv),
                cipherTextBase64 = PureBase64.encode(cipherBytes),
                manifest = manifest,
            )

            val archiveBytes = json.encodeToString(EncryptedBackupEnvelope.serializer(), envelope)
                .toByteArray(StandardCharsets.UTF_8)
            BackupExportResult.Success(archiveBytes = archiveBytes, manifest = manifest)
        } catch (e: Exception) {
            BackupExportResult.Error("ব্যাকআপ তৈরি করতে ব্যর্থ: ${e.localizedMessage ?: "Unknown error"}")
        }
    }

    suspend fun inspectAndValidateBackup(
        archiveBytes: ByteArray,
        passphrase: String,
    ): BackupValidationResult = withContext(Dispatchers.IO) {
        if (archiveBytes.isEmpty()) {
            return@withContext BackupValidationResult.Invalid("ব্যাকআপ ফাইলটি খালি।")
        }
        if (passphrase.isBlank()) {
            return@withContext BackupValidationResult.Invalid("ব্যাকআপ ডিক্রিপ্ট করতে পাসফ্রেজ দিন।")
        }

        try {
            val rawText = String(archiveBytes, StandardCharsets.UTF_8)
            val envelope = json.decodeFromString(EncryptedBackupEnvelope.serializer(), rawText)
            if (envelope.magic != "ADAPTIVE_DUA_BAK") {
                return@withContext BackupValidationResult.Invalid("অবৈধ ব্যাকআপ ফাইল ফরম্যাট।")
            }
            if (envelope.formatVersion > BACKUP_FORMAT_VERSION || envelope.formatVersion < 1) {
                return@withContext BackupValidationResult.Invalid("অসমর্থিত ব্যাকআপ সংস্করণ (v${envelope.formatVersion})।")
            }

            val salt = PureBase64.decode(envelope.saltBase64)
            val iv = PureBase64.decode(envelope.ivBase64)
            val cipherBytes = PureBase64.decode(envelope.cipherTextBase64)

            val aesKey = deriveAesKey(passphrase, salt, envelope.kdfIterations.coerceIn(10_000, 300_000))
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(128, iv))
            val plainBytes = cipher.doFinal(cipherBytes)

            val actualHash = sha256Hex(plainBytes)
            if (!actualHash.equals(envelope.manifest.payloadSha256, ignoreCase = true)) {
                return@withContext BackupValidationResult.Invalid("ব্যাকআপ ফাইলের অখণ্ডতা (Checksum) মেলেনি — ফাইলটি পরিবর্তিত বা ক্ষতিগ্রস্ত।")
            }

            val payload = json.decodeFromString(
                BackupPayload.serializer(),
                String(plainBytes, StandardCharsets.UTF_8),
            )
            val existingDuas = database.duaDao().getAllCatalogDuas()
            val existingIds = existingDuas.map { it.id }.toSet()
            val existingHashes = existingDuas.map { it.contentHash }.toSet()

            var matching = 0
            var novel = 0
            for (d in payload.duas) {
                if (d.id in existingIds || d.contentHash in existingHashes) matching++ else novel++
            }

            BackupValidationResult.Valid(
                manifest = envelope.manifest,
                payload = payload,
                matchingExistingDuas = matching,
                newDuasCount = novel,
            )
        } catch (_: javax.crypto.AEADBadTagException) {
            BackupValidationResult.Invalid("ভুল পাসফ্রেজ অথবা এনক্রিপ্টেড ব্যাকআপ ফাইলটি ক্ষতিগ্রস্ত।")
        } catch (_: Exception) {
            BackupValidationResult.Invalid("ব্যাকআপ ফাইল পড়া বা ডিক্রিপ্ট করা যায়নি।")
        }
    }

    suspend fun restoreBackup(
        validated: BackupValidationResult.Valid,
        strategy: RestoreConflictStrategy,
        updateWidgetsAfterRestore: Boolean = true,
    ): BackupRestoreResult = withContext(Dispatchers.IO) {
        try {
            val payload = validated.payload
            val restoredPaths = mutableMapOf<String, String>()
            val cacheDir = File(context.filesDir, "bg_cache").apply { mkdirs() }

            for (blob in payload.cachedAssets) {
                val safeName = File(blob.fileName).name.ifBlank { "${blob.backgroundId}.jpg" }
                val targetFile = File(cacheDir, safeName)
                targetFile.writeBytes(PureBase64.decode(blob.base64Bytes))
                restoredPaths[blob.backgroundId] = targetFile.absolutePath
            }

            val normalizedBackgrounds = payload.backgrounds.map { bg ->
                val restoredPath = restoredPaths[bg.id]
                if (restoredPath != null) bg.copy(localCachePath = restoredPath) else bg
            }

            database.withTransaction {
                val duaDao = database.duaDao()
                val feedbackDao = database.feedbackDao()
                val backgroundDao = database.backgroundDao()
                val usageSyncDao = database.usageAndSyncDao()

                if (strategy == RestoreConflictStrategy.REPLACE_ALL) {
                    duaDao.deleteAllDuas()
                    feedbackDao.clearFeedback()
                    feedbackDao.clearHistory()
                    feedbackDao.clearPreferences()
                    backgroundDao.deleteAll()
                    usageSyncDao.clearUsageEvents()
                    usageSyncDao.clearSyncSources()
                    usageSyncDao.clearCategories()

                    val normalizedDuas = payload.duas.map { it.withRebuiltSearchBlob() }
                    if (normalizedDuas.isNotEmpty()) duaDao.insertAll(normalizedDuas)
                    if (normalizedBackgrounds.isNotEmpty()) backgroundDao.insertAll(normalizedBackgrounds)
                    if (payload.feedbackHistory.isNotEmpty()) {
                        feedbackDao.insertAllFeedback(payload.feedbackHistory.map { it.copy(id = 0) })
                    }
                    if (payload.recommendationHistory.isNotEmpty()) {
                        feedbackDao.insertAllHistory(payload.recommendationHistory.map { it.copy(id = 0) })
                    }
                    if (payload.preferenceProfiles.isNotEmpty()) {
                        feedbackDao.upsertAllPreferences(payload.preferenceProfiles)
                    }
                    if (payload.usageEvents.isNotEmpty()) {
                        usageSyncDao.insertAllUsageEvents(payload.usageEvents.map { it.copy(id = 0) })
                    }
                    if (payload.syncSources.isNotEmpty()) {
                        usageSyncDao.upsertAllSyncSources(payload.syncSources)
                    }
                    if (payload.ummahCategories.isNotEmpty()) {
                        usageSyncDao.upsertCategories(payload.ummahCategories)
                    }
                } else {
                    // MERGE: preserve existing user items & add novel items, update matching favorites cleanly
                    val existingDuas = duaDao.getAllCatalogDuas()
                    val existingIds = existingDuas.map { it.id }.toSet()
                    val existingNormalized = existingDuas.map { DuaEntity.normalizeArabicForDedup(it.arabicText) }.toSet()
                    val novelDuas = payload.duas.filter { incoming ->
                        incoming.id !in existingIds &&
                            DuaEntity.normalizeArabicForDedup(incoming.arabicText) !in existingNormalized
                    }.map { it.withRebuiltSearchBlob() }
                    if (novelDuas.isNotEmpty()) duaDao.insertAll(novelDuas)

                    val existingBgIds = backgroundDao.getAllBackgrounds().map { it.id }.toSet()
                    val novelBgs = normalizedBackgrounds.filter { it.id !in existingBgIds }
                    if (novelBgs.isNotEmpty()) backgroundDao.insertAll(novelBgs)

                    if (payload.preferenceProfiles.isNotEmpty()) {
                        val currentProfiles = feedbackDao.getPreferenceProfiles().associateBy { it.category }.toMutableMap()
                        for (prof in payload.preferenceProfiles) {
                            val existingProf = currentProfiles[prof.category]
                            if (existingProf == null || prof.lastUpdated > existingProf.lastUpdated) {
                                currentProfiles[prof.category] = prof
                            }
                        }
                        feedbackDao.upsertAllPreferences(currentProfiles.values.toList())
                    }
                    if (payload.syncSources.isNotEmpty()) {
                        usageSyncDao.upsertAllSyncSources(payload.syncSources)
                    }
                    if (payload.ummahCategories.isNotEmpty()) {
                        usageSyncDao.upsertCategories(payload.ummahCategories)
                    }
                }
            }

            // Restore DataStore preferences
            prefsRepo.saveThemeMode(AppThemeMode.fromKey(payload.themeMode))
            val adjustedWidgetConfig = restoredPaths[payload.widgetConfig.activeBackgroundId]?.let { newPath ->
                payload.widgetConfig.copy(customImagePath = newPath)
            } ?: payload.widgetConfig
            prefsRepo.saveWidgetConfig(adjustedWidgetConfig)
            prefsRepo.savePersonalContext(payload.personalContext)
            prefsRepo.saveAppBehavior(payload.appBehavior)

            prefsRepo.saveAiApiConfig(
                protocol = payload.aiConfig.protocol,
                baseUrl = payload.aiConfig.baseUrl,
                modelName = payload.aiConfig.modelName,
                rawApiKey = payload.aiConfig.apiKeyPlaintext,
                aiEnabled = payload.aiConfig.aiEnabled,
            )
            prefsRepo.setPersonalizationEnabled(payload.aiConfig.personalizationEnabled)

            if (!payload.activeDuaId.isNullOrBlank()) {
                prefsRepo.setActiveDua(
                    duaId = payload.activeDuaId,
                    reason = payload.activeReason,
                    source = payload.activeSource,
                    manualPin = payload.manualPinnedDuaId == payload.activeDuaId,
                )
            }
            if (payload.manualPinnedDuaId.isNullOrBlank()) {
                prefsRepo.clearManualPin()
            }
            prefsRepo.markSeedInitialized(true)
            prefsRepo.markBackgroundSeedInitialized(true)

            if (updateWidgetsAfterRestore) {
                WidgetRefreshScheduler.ensureRotationIfWidgetsExist(context)
                WidgetUpdater.updateAllWidgets(context)
            }

            BackupRestoreResult.Success(
                restoredDuas = database.duaDao().countAll(),
                restoredBackgrounds = database.backgroundDao().countBackgrounds(),
            )
        } catch (e: Exception) {
            BackupRestoreResult.Error("পুনরুদ্ধার ব্যর্থ হয়েছে: ${e.localizedMessage ?: "Restore failed"}")
        }
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        val raw = factory.generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }

    private fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val KDF_ITERATIONS = 120_000
        private const val MAX_EMBEDDED_ASSET_BYTES = 512 * 1024
    }
}
