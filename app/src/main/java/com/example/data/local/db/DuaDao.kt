package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DuaDao {
    @Query("SELECT * FROM duas WHERE isVerified = 1 AND verificationStatus = 'VERIFIED' ORDER BY createdAt ASC")
    fun observeVerifiedDuas(): Flow<List<DuaEntity>>

    @Query("SELECT * FROM duas ORDER BY isVerified DESC, createdAt ASC")
    fun observeAllCatalogDuas(): Flow<List<DuaEntity>>

    @Query("SELECT * FROM duas ORDER BY isVerified DESC, createdAt ASC")
    suspend fun getAllCatalogDuas(): List<DuaEntity>

    @Query("SELECT * FROM duas WHERE isVerified = 1 AND verificationStatus = 'VERIFIED' ORDER BY createdAt ASC")
    suspend fun getVerifiedDuas(): List<DuaEntity>

    @Query("SELECT * FROM duas WHERE isVerified = 1 AND isFavorite = 1 ORDER BY createdAt ASC")
    fun observeFavoriteDuas(): Flow<List<DuaEntity>>

    @Query(
        """
        SELECT * FROM duas
        WHERE (:favoritesOnly = 0 OR isFavorite = 1)
          AND (:category IS NULL OR category = :category)
          AND (:verifiedOnly = 0 OR (isVerified = 1 AND verificationStatus = 'VERIFIED'))
          AND (
            :query = '' OR
            LOWER(titleBn) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(titleEn) LIKE '%' || LOWER(:query) || '%' OR
            arabicText LIKE '%' || :query || '%' OR
            LOWER(bengaliPronunciation) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(transliteration) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(bengaliMeaning) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(englishTranslation) LIKE '%' || LOWER(:query) || '%' OR
            LOWER(sourceReference) LIKE '%' || LOWER(:query) || '%'
          )
        ORDER BY isVerified DESC, createdAt ASC
        LIMIT :limit OFFSET :offset
        """,
    )
    suspend fun getPagedCatalogDuas(
        query: String,
        category: String?,
        favoritesOnly: Boolean,
        verifiedOnly: Boolean,
        limit: Int,
        offset: Int,
    ): List<DuaEntity>

    @Query("SELECT * FROM duas WHERE id = :id AND isVerified = 1 AND verificationStatus = 'VERIFIED' LIMIT 1")
    suspend fun getVerifiedDuaById(id: String): DuaEntity?

    @Query("SELECT * FROM duas WHERE id = :id LIMIT 1")
    suspend fun getAnyDuaById(id: String): DuaEntity?

    @Query("SELECT id FROM duas WHERE isFavorite = 1")
    suspend fun getFavoriteDuaIds(): List<String>

    @Query("SELECT DISTINCT category FROM duas ORDER BY category ASC")
    fun observeCategories(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM duas")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM duas WHERE isVerified = 1 AND verificationStatus = 'VERIFIED'")
    suspend fun countVerified(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(duas: List<DuaEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOne(dua: DuaEntity)

    @Query("UPDATE duas SET isFavorite = :isFavorite WHERE id = :duaId")
    suspend fun updateFavorite(duaId: String, isFavorite: Boolean)

    @Query(
        """
        UPDATE duas
        SET aiBengaliTranslation = :aiBengali,
            aiEnglishTranslation = :aiEnglish,
            aiTranslationModel = :modelName
        WHERE id = :duaId
        """,
    )
    suspend fun updateAiTranslations(
        duaId: String,
        aiBengali: String,
        aiEnglish: String,
        modelName: String,
    )

    @Query("DELETE FROM duas")
    suspend fun deleteAllDuas()
}
