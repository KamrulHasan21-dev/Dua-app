package com.example.data.repository

import androidx.sqlite.db.SimpleSQLiteQuery
import com.example.data.local.db.AppUsageEventEntity
import com.example.data.local.db.DuaDao
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaImportReport
import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.local.db.DuaVerificationStatus
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.FeedbackDao
import com.example.data.local.db.FeedbackEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationHistoryEntity
import com.example.data.local.db.UsageAndSyncDao
import com.example.data.local.db.VerifiedDuaImporter
import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.TranslationTargetLanguage
import com.example.domain.model.ContextTimeSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

sealed class UserDuaAddResult {
    data class Added(val dua: DuaEntity) : UserDuaAddResult()
    data class Duplicate(val reason: String) : UserDuaAddResult()
    data class Invalid(val reason: String) : UserDuaAddResult()
}

sealed class OnlineSyncResult {
    data class Success(val source: DuaSyncSourceEntity, val report: DuaImportReport) : OnlineSyncResult()
    data class Error(val message: String) : OnlineSyncResult()
}

class DuaRepository(
    private val duaDao: DuaDao,
    private val feedbackDao: FeedbackDao,
    private val usageAndSyncDao: UsageAndSyncDao,
    private val prefsRepo: UserPreferencesRepository,
    private val memoryRepository: AiMemoryRepository? = null,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    val allCatalogDuas: Flow<List<DuaEntity>> = duaDao.observeAllCatalogDuas()
    val verifiedDuas: Flow<List<DuaEntity>> = duaDao.observeVerifiedDuas()
    val favoriteDuas: Flow<List<DuaEntity>> = duaDao.observeFavoriteDuas()
    val categories: Flow<List<String>> = duaDao.observeCategories()
    val preferenceProfiles: Flow<List<PreferenceProfileEntity>> = feedbackDao.observePreferenceProfiles()
    val syncSources: Flow<List<DuaSyncSourceEntity>> = usageAndSyncDao.observeSyncSources()

    suspend fun ensureSeededIfFirstLaunch() {
        if (!prefsRepo.isSeedInitialized()) {
            if (duaDao.countAll() == 0) {
                duaDao.insertAll(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS)
            }
            prefsRepo.markSeedInitialized(true)
        }
    }

    suspend fun restoreVerifiedSeedDuas() {
        duaDao.insertAll(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS)
        prefsRepo.markSeedInitialized(true)
    }

    suspend fun getAllCatalogDuas(): List<DuaEntity> = duaDao.getAllCatalogDuas()

    suspend fun getVerifiedDuas(): List<DuaEntity> = duaDao.getVerifiedDuas()

    suspend fun getVerifiedDuaById(id: String): DuaEntity? = duaDao.getVerifiedDuaById(id)

    suspend fun getAnyDuaById(id: String): DuaEntity? = duaDao.getAnyDuaById(id)

    suspend fun getPagedCatalogDuas(
        query: String,
        category: String?,
        favoritesOnly: Boolean,
        verifiedOnly: Boolean,
        limit: Int = 30,
        offset: Int = 0,
    ): List<DuaEntity> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<Any>()

        if (favoritesOnly) {
            clauses.add("isFavorite = 1")
        }
        if (!category.isNullOrBlank()) {
            clauses.add("category = ?")
            args.add(category)
        }
        if (verifiedOnly) {
            clauses.add("(isVerified = 1 AND verificationStatus = 'VERIFIED')")
        }
        val tokens = DuaEntity.normalizeForSearch(query)
            .split(' ')
            .filter { it.isNotEmpty() }
        for (token in tokens) {
            clauses.add("searchBlob LIKE ?")
            args.add("%$token%")
        }

        val whereClause = if (clauses.isEmpty()) "" else "WHERE ${clauses.joinToString(" AND ")}"
        val sql = "SELECT * FROM duas $whereClause ORDER BY isVerified DESC, createdAt ASC LIMIT ? OFFSET ?"
        args.add(limit)
        args.add(offset)
        return duaDao.searchCatalogRaw(SimpleSQLiteQuery(sql, args.toTypedArray()))
    }

    suspend fun importVerifiedJson(
        rawJson: String,
        allowUnverifiedImport: Boolean = false,
        sourceType: String = DuaSourceType.IMPORTED,
        sourceAttribution: String = "",
    ): DuaImportReport {
        val existing = duaDao.getAllCatalogDuas()
        val report = VerifiedDuaImporter.parseAndValidate(
            rawJson = rawJson,
            existingDuas = existing,
            sourceType = sourceType,
            sourceAttributionDefault = sourceAttribution,
            allowUnverifiedImport = allowUnverifiedImport,
        )
        if (report.imported.isNotEmpty()) {
            duaDao.insertAll(report.imported)
        }
        return report
    }

    /**
     * Adds a user-submitted Dua clearly marked UNVERIFIED (never eligible for AI verified pool)
     * after performing normalized Arabic and content-hash duplicate detection.
     */
    suspend fun addUserDua(
        titleBn: String,
        arabicText: String,
        bengaliPronunciation: String,
        bengaliMeaning: String,
        englishTranslation: String,
        sourceNote: String,
        category: String,
    ): UserDuaAddResult {
        val cleanArabic = arabicText.trim()
        val cleanMeaning = bengaliMeaning.trim()
        val cleanCategory = category.trim().ifEmpty { "Personal Notes" }
        val cleanTitle = titleBn.trim().ifEmpty { cleanCategory }
        val cleanSource = sourceNote.trim().ifEmpty { "User Personal Entry (Unverified)" }

        if (cleanArabic.isEmpty() || cleanMeaning.isEmpty()) {
            return UserDuaAddResult.Invalid("আরবি পাঠ্য ও বাংলা অর্থ অবশ্যই লিখুন।")
        }

        val existing = duaDao.getAllCatalogDuas()
        val normArabic = DuaEntity.normalizeArabicForDedup(cleanArabic)
        val contentHash = DuaEntity.computeContentHash(cleanArabic, cleanSource)

        val duplicate = existing.firstOrNull { ex ->
            ex.contentHash == contentHash ||
                (normArabic.length >= 8 && DuaEntity.normalizeArabicForDedup(ex.arabicText) == normArabic)
        }
        if (duplicate != null) {
            return UserDuaAddResult.Duplicate("এই দোয়াটি ইতিমধ্যেই ডাটাবেসে আছে (${duplicate.titleBn})।")
        }

        val entity = DuaEntity(
            id = "user_${contentHash}_${System.currentTimeMillis()}",
            titleBn = cleanTitle,
            titleEn = cleanTitle,
            arabicText = cleanArabic,
            bengaliPronunciation = bengaliPronunciation.trim(),
            bengaliMeaning = cleanMeaning,
            englishTranslation = englishTranslation.trim(),
            sourceReference = cleanSource,
            category = cleanCategory,
            contextTags = "personal,custom",
            isVerified = false,
            verificationStatus = DuaVerificationStatus.UNVERIFIED,
            verificationNote = "অযাচাইকৃত (ব্যক্তিগত এন্ট্রি) — AI সুপারিশে ব্যবহৃত হবে না",
            sourceType = DuaSourceType.USER_ADDED,
            sourceAttribution = "User Added",
            contentHash = contentHash,
        )
        duaDao.insertOne(entity)
        return UserDuaAddResult.Added(entity)
    }

    suspend fun syncOnlineDuaSource(rawUrl: String, sourceName: String): OnlineSyncResult =
        withContext(Dispatchers.IO) {
            val parsed = rawUrl.trim().toHttpUrlOrNull()
            if (parsed == null || parsed.scheme != "https") {
                return@withContext OnlineSyncResult.Error("সঠিক HTTPS JSON সোর্স URL দিন।")
            }
            val cleanName = sourceName.trim().ifEmpty { parsed.host }
            try {
                val req = Request.Builder().url(parsed).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val failedSync = DuaSyncSourceEntity(
                            url = parsed.toString(),
                            name = cleanName,
                            lastSyncedAt = System.currentTimeMillis(),
                            importedCount = 0,
                            lastStatus = "HTTP ${resp.code}",
                        )
                        usageAndSyncDao.upsertSyncSource(failedSync)
                        return@withContext OnlineSyncResult.Error("সার্ভার ত্রুটি (HTTP ${resp.code})")
                    }
                    val body = resp.body?.string().orEmpty()
                    val existing = duaDao.getAllCatalogDuas()
                    val report = VerifiedDuaImporter.parseAndValidate(
                        rawJson = body,
                        existingDuas = existing,
                        sourceType = DuaSourceType.ONLINE_SYNC,
                        sourceAttributionDefault = parsed.toString(),
                        allowUnverifiedImport = false,
                    )
                    if (report.imported.isNotEmpty()) {
                        duaDao.insertAll(report.imported)
                    }
                    val statusMsg = if (report.errorMessage != null) {
                        report.errorMessage
                    } else {
                        "${report.imported.size} নতুন, ${report.duplicateCount} ডুপ্লিকেট বাদ"
                    }
                    val record = DuaSyncSourceEntity(
                        url = parsed.toString(),
                        name = cleanName,
                        lastSyncedAt = System.currentTimeMillis(),
                        importedCount = report.imported.size,
                        lastStatus = statusMsg,
                    )
                    usageAndSyncDao.upsertSyncSource(record)
                    if (report.errorMessage != null && report.imported.isEmpty()) {
                        OnlineSyncResult.Error(report.errorMessage)
                    } else {
                        OnlineSyncResult.Success(record, report)
                    }
                }
            } catch (_: Exception) {
                OnlineSyncResult.Error("নেটওয়ার্ক সিঙ্ক ব্যর্থ হয়েছে। HTTPS সংযোগ যাচাই করুন।")
            }
        }

    suspend fun clearAllDuas() {
        duaDao.deleteAllDuas()
        prefsRepo.clearManualPin()
    }

    suspend fun saveAiTranslation(
        duaId: String,
        targetLanguage: TranslationTargetLanguage,
        translatedText: String,
        modelName: String,
    ): DuaEntity? {
        val current = duaDao.getAnyDuaById(duaId) ?: return null
        val nextBn = if (targetLanguage == TranslationTargetLanguage.BENGALI) translatedText.trim() else current.aiBengaliTranslation
        val nextEn = if (targetLanguage == TranslationTargetLanguage.ENGLISH) translatedText.trim() else current.aiEnglishTranslation
        val nextModel = modelName.trim()
        val updated = current.copy(
            aiBengaliTranslation = nextBn,
            aiEnglishTranslation = nextEn,
            aiTranslationModel = nextModel,
        ).withRebuiltSearchBlob()
        duaDao.updateAiTranslations(
            duaId = duaId,
            aiBengali = nextBn,
            aiEnglish = nextEn,
            modelName = nextModel,
            searchBlob = updated.searchBlob,
        )
        return duaDao.getAnyDuaById(duaId)
    }

    suspend fun getLatestReactionForDua(duaId: String): String? =
        feedbackDao.getLatestReactionForDua(duaId)?.actionType

    fun observeLatestReactionForDua(duaId: String): Flow<String?> =
        feedbackDao.observeLatestReactionForDua(duaId).map { it?.actionType }

    suspend fun toggleFavorite(dua: DuaEntity): Boolean {
        val next = !dua.isFavorite
        duaDao.updateFavorite(dua.id, next)
        feedbackDao.insertFeedback(
            FeedbackEntity(
                duaId = dua.id,
                actionType = if (next) FeedbackActionType.FAVORITE else FeedbackActionType.UNFAVORITE,
                timeSlot = "",
            ),
        )
        memoryRepository?.recordFeedbackFavorite(dua, next)
        return next
    }

    suspend fun recordLike(dua: DuaEntity, timeSlot: String) {
        feedbackDao.insertFeedback(
            FeedbackEntity(
                duaId = dua.id,
                actionType = FeedbackActionType.LIKE,
                timeSlot = timeSlot,
            ),
        )
        val current = feedbackDao.getPreferenceByCategory(dua.category)
        val newScore = min(3.0, (current?.score ?: 0.0) + 0.35)
        feedbackDao.upsertPreference(
            PreferenceProfileEntity(
                category = dua.category,
                score = newScore,
                likeCount = (current?.likeCount ?: 0) + 1,
                dislikeCount = current?.dislikeCount ?: 0,
                lastUpdated = System.currentTimeMillis(),
            ),
        )
        memoryRepository?.recordFeedbackLike(dua)
    }

    suspend fun recordDislike(dua: DuaEntity, timeSlot: String) {
        feedbackDao.insertFeedback(
            FeedbackEntity(
                duaId = dua.id,
                actionType = FeedbackActionType.DISLIKE,
                timeSlot = timeSlot,
            ),
        )
        val current = feedbackDao.getPreferenceByCategory(dua.category)
        val newScore = max(-2.5, (current?.score ?: 0.0) - 0.45)
        feedbackDao.upsertPreference(
            PreferenceProfileEntity(
                category = dua.category,
                score = newScore,
                likeCount = current?.likeCount ?: 0,
                dislikeCount = (current?.dislikeCount ?: 0) + 1,
                lastUpdated = System.currentTimeMillis(),
            ),
        )
        memoryRepository?.recordFeedbackDislike(dua)
    }

    suspend fun logUsageEvent(
        eventType: String,
        duaId: String? = null,
        category: String = "",
        timeSlot: String = ContextTimeSlot.current().key,
    ) {
        usageAndSyncDao.insertUsageEvent(
            AppUsageEventEntity(
                eventType = eventType,
                duaId = duaId,
                category = category,
                timeSlot = timeSlot,
            ),
        )
    }

    suspend fun getRecentUsageEvents(limit: Int = 40): List<AppUsageEventEntity> =
        usageAndSyncDao.getRecentUsageEvents(limit)

    suspend fun recordRecommendation(duaId: String, timeSlot: String, source: String, reason: String) {
        feedbackDao.insertHistory(
            RecommendationHistoryEntity(
                duaId = duaId,
                timeSlot = timeSlot,
                source = source,
                reason = reason,
            ),
        )
    }

    suspend fun getRecentHistory(limit: Int = 20): List<RecommendationHistoryEntity> =
        feedbackDao.getRecentHistory(limit)

    suspend fun getRecentFeedback(limit: Int = 50): List<FeedbackEntity> =
        feedbackDao.getRecentFeedback(limit)

    suspend fun getPreferenceProfiles(): List<PreferenceProfileEntity> =
        feedbackDao.getPreferenceProfiles()

    suspend fun resetLearningData() {
        feedbackDao.clearPreferences()
        feedbackDao.clearFeedback()
        feedbackDao.clearHistory()
        usageAndSyncDao.clearUsageEvents()
    }
}
