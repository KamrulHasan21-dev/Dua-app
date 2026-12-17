package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BackgroundDao {
    @Query("SELECT * FROM backgrounds ORDER BY isFavorite DESC, createdAt ASC")
    fun observeAllBackgrounds(): Flow<List<BackgroundItemEntity>>

    @Query("SELECT * FROM backgrounds ORDER BY createdAt ASC")
    suspend fun getAllBackgrounds(): List<BackgroundItemEntity>

    @Query("SELECT * FROM backgrounds WHERE id = :id LIMIT 1")
    suspend fun getBackgroundById(id: String): BackgroundItemEntity?

    @Query("SELECT COUNT(*) FROM backgrounds")
    suspend fun countBackgrounds(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<BackgroundItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: BackgroundItemEntity)

    @Query("UPDATE backgrounds SET isFavorite = :favorite WHERE id = :id")
    suspend fun updateFavorite(id: String, favorite: Boolean)

    @Query("UPDATE backgrounds SET isLockedManual = CASE WHEN id = :id THEN :locked ELSE 0 END")
    suspend fun setManualLock(id: String, locked: Boolean)

    @Query("UPDATE backgrounds SET isLockedManual = 0")
    suspend fun clearAllLocks()

    @Query("DELETE FROM backgrounds WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM backgrounds")
    suspend fun deleteAll()
}

@Dao
interface UsageAndSyncDao {
    @Insert
    suspend fun insertUsageEvent(event: AppUsageEventEntity)

    @Insert
    suspend fun insertAllUsageEvents(events: List<AppUsageEventEntity>)

    @Query("SELECT * FROM usage_events ORDER BY timestamp DESC LIMIT :limit")
    suspend fun getRecentUsageEvents(limit: Int = 50): List<AppUsageEventEntity>

    @Query("SELECT * FROM usage_events ORDER BY timestamp ASC")
    suspend fun getAllUsageEvents(): List<AppUsageEventEntity>

    @Query("DELETE FROM usage_events")
    suspend fun clearUsageEvents()

    @Query("SELECT * FROM dua_sync_sources ORDER BY lastSyncedAt DESC")
    fun observeSyncSources(): Flow<List<DuaSyncSourceEntity>>

    @Query("SELECT * FROM dua_sync_sources ORDER BY lastSyncedAt DESC")
    suspend fun getAllSyncSources(): List<DuaSyncSourceEntity>

    @Query("SELECT * FROM dua_sync_sources WHERE url = :url LIMIT 1")
    suspend fun getSyncSource(url: String): DuaSyncSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSyncSource(source: DuaSyncSourceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllSyncSources(sources: List<DuaSyncSourceEntity>)

    @Query("DELETE FROM dua_sync_sources WHERE url = :url")
    suspend fun deleteSyncSource(url: String)

    @Query("DELETE FROM dua_sync_sources")
    suspend fun clearSyncSources()

    @Query("SELECT * FROM ummah_categories ORDER BY name ASC")
    fun observeCategories(): Flow<List<DuaCategoryEntity>>

    @Query("SELECT * FROM ummah_categories ORDER BY name ASC")
    suspend fun getAllSyncedCategories(): List<DuaCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategories(categories: List<DuaCategoryEntity>)

    @Query("DELETE FROM ummah_categories")
    suspend fun clearCategories()
}
