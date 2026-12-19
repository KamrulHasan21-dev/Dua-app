package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RawQuery
import androidx.sqlite.db.SupportSQLiteQuery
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

    @RawQuery
    suspend fun searchCatalogRaw(query: SupportSQLiteQuery): List<DuaEntity>

    @Query("SELECT * FROM duas WHERE id = :id AND isVerified = 1 AND verificationStatus = 'VERIFIED' LIMIT 1")
    suspend fun getVerifiedDuaById(id: String): DuaEntity?

    @Query("SELECT * FROM duas WHERE id = :id LIMIT 1")
    suspend fun getAnyDuaById(id: String): DuaEntity?

    @Query("SELECT id FROM duas WHERE isFavorite = 1")
    suspend fun getFavoriteDuaIds(): List<String>

    @Query("SELECT DISTINCT category FROM duas ORDER BY category ASC")
    fun observeCategories(): Flow<List<String>>

    @Query("SELECT * FROM duas WHERE quranRef = :quranRef LIMIT 1")
    suspend fun getByQuranRef(quranRef: String): DuaEntity?

    @Query("SELECT COUNT(*) FROM duas")
    suspend fun countAll(): Int

    @Query("SELECT COUNT(*) FROM duas WHERE isVerified = 1 AND verificationStatus = 'VERIFIED'")
    suspend fun countVerified(): Int

    @Query("SELECT COUNT(*) FROM duas WHERE quranRef != ''")
    suspend fun countQuranic(): Int

    @Query("SELECT COUNT(*) FROM duas WHERE audioUrl != ''")
    suspend fun countWithAudio(): Int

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
            aiTranslationModel = :modelName,
            searchBlob = :searchBlob
        WHERE id = :duaId
        """,
    )
    suspend fun updateAiTranslations(
        duaId: String,
        aiBengali: String,
        aiEnglish: String,
        modelName: String,
        searchBlob: String,
    )

    @Query("DELETE FROM duas")
    suspend fun deleteAllDuas()
}
