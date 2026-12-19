package com.example.data.repository

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import com.example.audio.DuaAudioCache
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.db.QuranDao
import com.example.data.local.db.QuranSurahEntity
import com.example.data.local.prefs.QuranLastRead
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.sources.QuranReaderApi
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

@JsonClass(generateAdapter = true)
internal data class QuranSurahSeedJson(
    @Json(name = "number") val number: Int,
    @Json(name = "arabicName") val arabicName: String,
    @Json(name = "bengaliName") val bengaliName: String,
    @Json(name = "englishName") val englishName: String,
    @Json(name = "englishNameTranslation") val englishNameTranslation: String = "",
    @Json(name = "ayahCount") val ayahCount: Int,
    @Json(name = "revelationType") val revelationType: String,
    @Json(name = "startJuz") val startJuz: Int,
)

/**
 * Repository for the isolated Quran reader (quran_surah & quran_ayah tables).
 * Never interacts with the `duas` table, widget rotation, or AI recommendations.
 */
class QuranRepository(
    private val context: Context,
    private val quranDao: QuranDao,
    private val prefsRepo: UserPreferencesRepository,
    private val api: QuranReaderApi = QuranReaderApi(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) {
    val allSurahs: Flow<List<QuranSurahEntity>> = quranDao.observeAllSurahs()
    val downloadedSurahCount: Flow<Int> = quranDao.observeDownloadedSurahCount()
    val lastRead: Flow<QuranLastRead> = prefsRepo.quranLastRead
    val bookmarkedAyahs: Flow<List<QuranAyahEntity>> = quranDao.observeBookmarkedAyahs()

    fun observeSurah(surahNumber: Int): Flow<QuranSurahEntity?> = quranDao.observeSurah(surahNumber)

    fun observeAyahsForSurah(surahNumber: Int): Flow<List<QuranAyahEntity>> =
        quranDao.observeAyahsForSurah(surahNumber)

    suspend fun getSurahByNumber(surahNumber: Int): QuranSurahEntity? =
        quranDao.getSurahByNumber(surahNumber)

    suspend fun getAyahsForSurah(surahNumber: Int): List<QuranAyahEntity> =
        quranDao.getAyahsForSurah(surahNumber)

    suspend fun ensureSurahsSeeded() = withContext(Dispatchers.IO) {
        val count = quranDao.getSurahCount()
        if (count >= TOTAL_SURAHS) return@withContext
        val json = context.assets.open(SURAHS_ASSET_PATH).bufferedReader().use { it.readText() }
        val seeds = parseSurahSeedJson(json)
        if (seeds.isNotEmpty()) {
            quranDao.seedSurahsPreservingState(seeds)
        }
    }

    internal fun parseSurahSeedJson(rawJson: String): List<QuranSurahEntity> {
        val type = Types.newParameterizedType(List::class.java, QuranSurahSeedJson::class.java)
        val adapter = moshi.adapter<List<QuranSurahSeedJson>>(type)
        val items = runCatching { adapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull().orEmpty()
        return items.map {
            QuranSurahEntity(
                number = it.number,
                arabicName = it.arabicName,
                bengaliName = it.bengaliName,
                englishName = it.englishName,
                englishNameTranslation = it.englishNameTranslation,
                ayahCount = it.ayahCount,
                revelationType = it.revelationType,
                startJuz = it.startJuz,
            )
        }
    }

    /**
     * Loads a surah from local Room cache; downloads once on demand if missing.
     */
    suspend fun ensureSurahLoaded(surahNumber: Int, forceRefresh: Boolean = false): List<QuranAyahEntity> =
        withContext(Dispatchers.IO) {
            ensureSurahsSeeded()
            if (!forceRefresh) {
                val cached = quranDao.getAyahsForSurah(surahNumber)
                val expected = quranDao.getSurahByNumber(surahNumber)?.ayahCount ?: 0
                if (cached.isNotEmpty() && (expected == 0 || cached.size >= expected)) {
                    return@withContext cached
                }
            }
            val fetched = api.fetchSurah(surahNumber)
            quranDao.saveSurahAyahsPreservingBookmarks(
                surahNumber = surahNumber,
                ayahs = fetched,
                downloadedAt = System.currentTimeMillis(),
            )
            quranDao.getAyahsForSurah(surahNumber)
        }

    /**
     * Resumable download of all 114 surahs into Room. Skips surahs already marked downloaded.
     */
    suspend fun downloadMissingSurahs(
        shouldStop: () -> Boolean = { false },
        onProgress: suspend (completed: Int, total: Int, currentSurah: Int) -> Unit = { _, _, _ -> },
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        ensureSurahsSeeded()
        val alreadyDone = quranDao.getDownloadedSurahNumbers().toMutableSet()
        var completed = alreadyDone.size
        onProgress(completed, TOTAL_SURAHS, 0)

        for (surah in 1..TOTAL_SURAHS) {
            if (shouldStop()) break
            if (surah in alreadyDone) continue
            val fetched = api.fetchSurah(surah)
            quranDao.saveSurahAyahsPreservingBookmarks(
                surahNumber = surah,
                ayahs = fetched,
                downloadedAt = System.currentTimeMillis(),
            )
            alreadyDone.add(surah)
            completed = alreadyDone.size
            onProgress(completed, TOTAL_SURAHS, surah)
        }
        completed to TOTAL_SURAHS
    }

    /**
     * Optional offline caching of a surah's reciter audio inside the shared 100 MB SimpleCache.
     */
    @OptIn(UnstableApi::class)
    suspend fun downloadSurahAudioOffline(
        surahNumber: Int,
        reciterId: String,
        onProgress: (downloaded: Int, total: Int) -> Unit = { _, _ -> },
    ): Boolean = withContext(Dispatchers.IO) {
        val ayahs = ensureSurahLoaded(surahNumber)
        if (ayahs.isEmpty()) return@withContext false
        val cacheDataSource = (DuaAudioCache.buildDataSourceFactory(context).createDataSource() as CacheDataSource)
        var succeeded = 0
        ayahs.forEachIndexed { idx, ayah ->
            val url = resolveAudioUrl(ayah, reciterId)
            if (url.isNotBlank()) {
                val ok = runCatching {
                    val spec = DataSpec(Uri.parse(url))
                    CacheWriter(cacheDataSource, spec, null, null).cache()
                }.isSuccess
                if (ok) succeeded++
            }
            onProgress(idx + 1, ayahs.size)
        }
        val complete = succeeded == ayahs.size
        if (complete) {
            quranDao.markSurahAudioDownloaded(surahNumber, true)
        }
        complete
    }

    suspend fun toggleBookmark(surahNumber: Int, ayahNumber: Int): Boolean = withContext(Dispatchers.IO) {
        val current = quranDao.getAyah(surahNumber, ayahNumber) ?: return@withContext false
        val next = !current.isBookmarked
        quranDao.setAyahBookmarked(surahNumber, ayahNumber, next)
        next
    }

    suspend fun saveLastRead(surahNumber: Int, ayahNumber: Int, surahNameBn: String) {
        prefsRepo.saveQuranLastRead(surahNumber, ayahNumber, surahNameBn)
    }

    suspend fun findStartLocationForJuz(juz: Int): Pair<Int, Int> = withContext(Dispatchers.IO) {
        ensureSurahsSeeded()
        val cachedAyah = quranDao.getFirstAyahInJuz(juz)
        if (cachedAyah != null) {
            return@withContext cachedAyah.surahNumber to cachedAyah.ayahNumber
        }
        val surah = quranDao.getAllSurahs()
            .firstOrNull { it.startJuz == juz }
            ?: quranDao.getAllSurahs().lastOrNull { it.startJuz <= juz }
        (surah?.number ?: 1) to 1
    }

    companion object {
        const val TOTAL_SURAHS = 114
        const val TOTAL_AYAHS = 6236
        const val SURAHS_ASSET_PATH = "quran_surahs.json"

        /**
         * Pure surah filter reusing DuaEntity.normalizeForSearch so Bengali/English/Arabic/number
         * search matches the Dua Library search behavior.
         */
        fun filterSurahs(
            surahs: List<QuranSurahEntity>,
            query: String,
            juzFilter: Int? = null,
        ): List<QuranSurahEntity> {
            val byJuz = if (juzFilter != null && juzFilter in 1..30) {
                surahs.filter { it.startJuz == juzFilter }
            } else {
                surahs
            }
            val normalizedQuery = DuaEntity.normalizeForSearch(query)
            if (normalizedQuery.isBlank()) return byJuz
            val tokens = normalizedQuery.split(' ').filter { it.isNotBlank() }
            return byJuz.filter { surah ->
                tokens.all { token -> surah.searchBlob.contains(token) }
            }
        }

        fun resolveAudioUrl(ayah: QuranAyahEntity, reciterId: String): String {
            return when {
                ayah.globalNumber > 0 -> QuranReaderApi.buildAyahAudioUrl(ayah.globalNumber, reciterId)
                ayah.audioUrl.isNotBlank() -> com.example.audio.DuaAudioResolver.applyReciterToUrlIfSupported(
                    ayah.audioUrl,
                    reciterId,
                )
                else -> ""
            }
        }
    }
}
