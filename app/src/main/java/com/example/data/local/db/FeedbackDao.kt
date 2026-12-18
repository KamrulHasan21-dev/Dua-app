package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedbackDao {
    @Insert
    suspend fun insertFeedback(feedback: FeedbackEntity)

    @Insert
    suspend fun insertAllFeedback(items: List<FeedbackEntity>)

    @Query("SELECT * FROM feedback_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentFeedback(limit: Int = 50): List<FeedbackEntity>

    @Query("SELECT * FROM feedback_events ORDER BY timestamp ASC")
    suspend fun getAllFeedback(): List<FeedbackEntity>

    @Query("SELECT * FROM feedback_events ORDER BY timestamp DESC LIMIT :limit")
    fun observeRecentFeedback(limit: Int = 30): Flow<List<FeedbackEntity>>

    @Query("SELECT * FROM feedback_events WHERE duaId = :duaId AND actionType IN ('LIKE', 'DISLIKE') ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestReactionForDua(duaId: String): FeedbackEntity?

    @Query("SELECT * FROM feedback_events WHERE duaId = :duaId AND actionType IN ('LIKE', 'DISLIKE') ORDER BY timestamp DESC LIMIT 1")
    fun observeLatestReactionForDua(duaId: String): Flow<FeedbackEntity?>

    @Insert
    suspend fun insertHistory(history: RecommendationHistoryEntity)

    @Insert
    suspend fun insertAllHistory(items: List<RecommendationHistoryEntity>)

    @Query("SELECT * FROM recommendation_history ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentHistory(limit: Int = 20): List<RecommendationHistoryEntity>

    @Query("SELECT * FROM recommendation_history ORDER BY timestamp ASC")
    suspend fun getAllHistory(): List<RecommendationHistoryEntity>

    @Query("SELECT * FROM recommendation_history ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatestHistory(): RecommendationHistoryEntity?

    @Query("SELECT * FROM preference_profile ORDER BY score DESC")
    fun observePreferenceProfiles(): Flow<List<PreferenceProfileEntity>>

    @Query("SELECT * FROM preference_profile")
    suspend fun getPreferenceProfiles(): List<PreferenceProfileEntity>

    @Query("SELECT * FROM preference_profile WHERE category = :category LIMIT 1")
    suspend fun getPreferenceByCategory(category: String): PreferenceProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreference(profile: PreferenceProfileEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllPreferences(profiles: List<PreferenceProfileEntity>)

    @Query("DELETE FROM preference_profile")
    suspend fun clearPreferences()

    @Query("DELETE FROM feedback_events")
    suspend fun clearFeedback()

    @Query("DELETE FROM recommendation_history")
    suspend fun clearHistory()
}
