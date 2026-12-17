package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DuaDao {
    @Query("SELECT * FROM duas WHERE isVerified = 1 ORDER BY createdAt ASC")
    fun observeVerifiedDuas(): Flow<List<DuaEntity>>

    @Query("SELECT * FROM duas WHERE isVerified = 1 ORDER BY createdAt ASC")
    suspend fun getVerifiedDuas(): List<DuaEntity>

    @Query("SELECT * FROM duas WHERE isVerified = 1 AND isFavorite = 1 ORDER BY createdAt ASC")
    fun observeFavoriteDuas(): Flow<List<DuaEntity>>

    @Query("SELECT * FROM duas WHERE id = :id AND isVerified = 1 LIMIT 1")
    suspend fun getVerifiedDuaById(id: String): DuaEntity?

    @Query("SELECT DISTINCT category FROM duas WHERE isVerified = 1 ORDER BY category ASC")
    fun observeCategories(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM duas")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(duas: List<DuaEntity>)

    @Query("UPDATE duas SET isFavorite = :isFavorite WHERE id = :duaId")
    suspend fun updateFavorite(duaId: String, isFavorite: Boolean)

    @Query("DELETE FROM duas")
    suspend fun deleteAllDuas()
}
