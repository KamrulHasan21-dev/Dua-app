package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface QuranDao {

    @Query("SELECT * FROM quran_surah ORDER BY number ASC")
    fun observeAllSurahs(): Flow<List<QuranSurahEntity>>

    @Query("SELECT * FROM quran_surah ORDER BY number ASC")
    suspend fun getAllSurahs(): List<QuranSurahEntity>

    @Query("SELECT * FROM quran_surah WHERE number = :surahNumber LIMIT 1")
    suspend fun getSurahByNumber(surahNumber: Int): QuranSurahEntity?

    @Query("SELECT * FROM quran_surah WHERE number = :surahNumber LIMIT 1")
    fun observeSurah(surahNumber: Int): Flow<QuranSurahEntity?>

    @Query("SELECT COUNT(*) FROM quran_surah")
    suspend fun getSurahCount(): Int

    @Query("SELECT COUNT(*) FROM quran_surah WHERE isDownloaded = 1")
    fun observeDownloadedSurahCount(): Flow<Int>

    @Query("SELECT number FROM quran_surah WHERE isDownloaded = 1 ORDER BY number ASC")
    suspend fun getDownloadedSurahNumbers(): List<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSurahs(surahs: List<QuranSurahEntity>)

    @Transaction
    suspend fun seedSurahsPreservingState(seeds: List<QuranSurahEntity>) {
        val existing = getAllSurahs().associateBy { it.number }
        val merged = seeds.map { seed ->
            val prev = existing[seed.number]
            if (prev == null) {
                seed
            } else {
                seed.copy(
                    isDownloaded = prev.isDownloaded,
                    downloadedAt = prev.downloadedAt,
                    audioDownloaded = prev.audioDownloaded,
                )
            }
        }
        upsertSurahs(merged)
    }

    @Query("UPDATE quran_surah SET isDownloaded = 1, downloadedAt = :downloadedAt WHERE number = :surahNumber")
    suspend fun markSurahDownloaded(surahNumber: Int, downloadedAt: Long)

    @Query("UPDATE quran_surah SET audioDownloaded = :downloaded WHERE number = :surahNumber")
    suspend fun markSurahAudioDownloaded(surahNumber: Int, downloaded: Boolean)

    @Query("SELECT * FROM quran_ayah WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    fun observeAyahsForSurah(surahNumber: Int): Flow<List<QuranAyahEntity>>

    @Query("SELECT * FROM quran_ayah WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    suspend fun getAyahsForSurah(surahNumber: Int): List<QuranAyahEntity>

    @Query("SELECT COUNT(*) FROM quran_ayah WHERE surahNumber = :surahNumber")
    suspend fun getAyahCountForSurah(surahNumber: Int): Int

    @Query("SELECT * FROM quran_ayah WHERE isBookmarked = 1 ORDER BY surahNumber ASC, ayahNumber ASC")
    fun observeBookmarkedAyahs(): Flow<List<QuranAyahEntity>>

    @Query("SELECT * FROM quran_ayah WHERE juz = :juz ORDER BY surahNumber ASC, ayahNumber ASC LIMIT 1")
    suspend fun getFirstAyahInJuz(juz: Int): QuranAyahEntity?

    @Query("SELECT * FROM quran_ayah WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getAyah(surahNumber: Int, ayahNumber: Int): QuranAyahEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAyahs(ayahs: List<QuranAyahEntity>)

    @Transaction
    suspend fun saveSurahAyahsPreservingBookmarks(
        surahNumber: Int,
        ayahs: List<QuranAyahEntity>,
        downloadedAt: Long,
    ) {
        val existingBookmarks = getAyahsForSurah(surahNumber)
            .filter { it.isBookmarked }
            .map { it.ayahNumber }
            .toSet()
        val merged = ayahs.map { ayah ->
            if (ayah.ayahNumber in existingBookmarks) ayah.copy(isBookmarked = true) else ayah
        }
        upsertAyahs(merged)
        markSurahDownloaded(surahNumber, downloadedAt)
    }

    @Query("UPDATE quran_ayah SET isBookmarked = :bookmarked WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber")
    suspend fun setAyahBookmarked(surahNumber: Int, ayahNumber: Int, bookmarked: Boolean)
}
