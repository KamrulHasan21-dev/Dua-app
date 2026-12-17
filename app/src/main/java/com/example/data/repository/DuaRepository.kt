package com.example.data.repository

import com.example.data.local.db.DuaDao
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaImportReport
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.FeedbackDao
import com.example.data.local.db.FeedbackEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationHistoryEntity
import com.example.data.local.db.VerifiedDuaImporter
import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.local.prefs.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlin.math.max
import kotlin.math.min

class DuaRepository(
    private val duaDao: DuaDao,
    private val feedbackDao: FeedbackDao,
    private val prefsRepo: UserPreferencesRepository,
) {
    val verifiedDuas: Flow<List<DuaEntity>> = duaDao.observeVerifiedDuas()
    val favoriteDuas: Flow<List<DuaEntity>> = duaDao.observeFavoriteDuas()
    val categories: Flow<List<String>> = duaDao.observeCategories()
    val preferenceProfiles: Flow<List<PreferenceProfileEntity>> = feedbackDao.observePreferenceProfiles()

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

    suspend fun getVerifiedDuas(): List<DuaEntity> = duaDao.getVerifiedDuas()

    suspend fun getVerifiedDuaById(id: String): DuaEntity? = duaDao.getVerifiedDuaById(id)

    suspend fun importVerifiedJson(rawJson: String): DuaImportReport {
        val report = VerifiedDuaImporter.parseAndValidate(rawJson)
        if (report.imported.isNotEmpty()) {
            duaDao.insertAll(report.imported)
        }
        return report
    }

    suspend fun clearAllDuas() {
        duaDao.deleteAllDuas()
        prefsRepo.clearManualPin()
    }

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
    }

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
    }
}
