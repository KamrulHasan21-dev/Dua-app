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
import android.util.Log
import com.example.data.local.prefs.BengaliTranslatorOption
import com.example.data.local.prefs.QuranLastRead
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.sources.BengaliMeaningSourceChain
import com.example.data.remote.sources.QuranReaderApi
import java.util.concurrent.ConcurrentHashMap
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
    private val bengaliSourceChain: BengaliMeaningSourceChain = BengaliMeaningSourceChain(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
    private val quranApiSource: com.example.data.remote.sources.QuranApiPagesDevSource =
        com.example.data.remote.sources.QuranApiPagesDevSource(moshi = moshi),
) {
    private val attributionBySurah = ConcurrentHashMap<Int, String>()

    fun getTranslatorAttribution(surahNumber: Int): String =
        attributionBySurah[surahNumber]
            ?: BengaliTranslatorOption.DEFAULTS.first().let { "${it.labelBn} (${it.providerName})" }

    suspend fun loadTranslatorAttributionFromDb(surahNumber: Int): String = withContext(Dispatchers.IO) {
        attributionBySurah[surahNumber]?.let { return@withContext it }
        val stored = quranDao.getAyahsForSurah(surahNumber).firstOrNull()?.sourceName?.trim().orEmpty()
        if (stored.isNotBlank()) {
            attributionBySurah[surahNumber] = stored
            stored
        } else {
            getTranslatorAttribution(surahNumber)
        }
    }

    /**
     * Ordered Arabic audio fallback chain per ayah:
     *   1. chosen reciter on alquran.cloud (when globalNumber > 0)
     *   2. Quran API `originalUrl` (everyayah.com)
     *   3. Quran API `url` (github pages)
     */
    suspend fun resolveArabicAudioFallbackUrls(
        ayah: QuranAyahEntity,
        reciterId: String,
    ): List<String> = withContext(Dispatchers.IO) {
        val urls = LinkedHashSet<String>()
        val primary = resolveAudioUrl(ayah, reciterId)
        if (primary.isNotBlank()) urls.add(primary)
        val quranApiUrls = runCatching {
            quranApiSource.resolveArabicFallbackUrlsForAyah(
                surahNumber = ayah.surahNumber,
                ayahNumber = ayah.ayahNumber,
                reciterId = reciterId,
            )
        }.getOrDefault(emptyList())
        urls.addAll(quranApiUrls.filter { it.isNotBlank() })
        urls.toList()
    }

    suspend fun listAvailableBengaliTranslators(): List<BengaliTranslatorOption> =
        bengaliSourceChain.listAllAvailableEditions()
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
     * ROOT CAUSE FIX: Never silently return Arabic-only cached rows when bengaliText is blank —
     * automatically backfill Bengali meaning from the BengaliMeaningSourceChain.
     */
    suspend fun ensureSurahLoaded(
        surahNumber: Int,
        forceRefresh: Boolean = false,
        preferredBengaliEditionId: String? = null,
    ): List<QuranAyahEntity> = withContext(Dispatchers.IO) {
        ensureSurahsSeeded()
        val chosenEdition = preferredBengaliEditionId?.takeIf { it.isNotBlank() }
            ?: runCatching { prefsRepo.getVoiceSettingsSnapshot().bengaliTranslatorId }.getOrNull()
            ?: BengaliTranslatorOption.DEFAULT_ID

        if (!forceRefresh) {
            val cached = quranDao.getAyahsForSurah(surahNumber)
            val expected = quranDao.getSurahByNumber(surahNumber)?.ayahCount ?: 0
            val completeCount = cached.isNotEmpty() && (expected == 0 || cached.size >= expected)
            val missingBengali = cached.any { it.bengaliText.isBlank() }
            if (completeCount && !missingBengali) {
                return@withContext cached
            }
            if (completeCount && missingBengali) {
                Log.d(TAG, "Surah $surahNumber cached but missing Bengali text — backfilling via chain")
                val patched = enrichWithBengaliChain(surahNumber, cached, chosenEdition)
                quranDao.saveSurahAyahsPreservingBookmarks(
                    surahNumber = surahNumber,
                    ayahs = patched,
                    downloadedAt = System.currentTimeMillis(),
                )
                return@withContext quranDao.getAyahsForSurah(surahNumber)
            }
        }

        val fetched = api.fetchSurah(surahNumber, preferredBengaliEditionId = chosenEdition)
        val enriched = if (fetched.any { it.bengaliText.isBlank() } ||
            chosenEdition.startsWith("qc:") ||
            chosenEdition.startsWith("fw:") ||
            chosenEdition.startsWith("qapi:") ||
            chosenEdition.startsWith("ummah:")
        ) {
            enrichWithBengaliChain(surahNumber, fetched, chosenEdition)
        } else {
            val fromApi = fetched.firstOrNull()?.sourceName?.trim().orEmpty()
            val label = if (fromApi.isNotBlank() && fromApi != "Al Quran Cloud") {
                fromApi
            } else {
                val opt = BengaliTranslatorOption.byId(chosenEdition)
                "${opt.labelBn} (${opt.providerName})"
            }
            attributionBySurah[surahNumber] = label
            fetched.map { it.copy(sourceName = label) }
        }
        quranDao.saveSurahAyahsPreservingBookmarks(
            surahNumber = surahNumber,
            ayahs = enriched,
            downloadedAt = System.currentTimeMillis(),
        )
        quranDao.getAyahsForSurah(surahNumber)
    }

    /**
     * Explicitly updates a cached surah's Bengali translation when the user picks a new translator.
     */
    suspend fun refreshBengaliTextForSurah(
        surahNumber: Int,
        preferredEditionId: String,
    ): List<QuranAyahEntity> = withContext(Dispatchers.IO) {
        val current = quranDao.getAyahsForSurah(surahNumber)
        if (current.isEmpty()) {
            return@withContext ensureSurahLoaded(
                surahNumber = surahNumber,
                forceRefresh = true,
                preferredBengaliEditionId = preferredEditionId,
            )
        }
        val bnResult = bengaliSourceChain.fetchBestForSurah(surahNumber, preferredEditionId)
            ?: return@withContext current
        attributionBySurah[surahNumber] = bnResult.attributionLabelBn
        val updated = current.map { ayah ->
            val newText = bnResult.textByAyah[ayah.ayahNumber]?.takeIf { it.isNotBlank() }
            if (newText != null) {
                ayah.copy(
                    bengaliText = newText,
                    sourceName = bnResult.attributionLabelBn,
                )
            } else ayah
        }
        quranDao.saveSurahAyahsPreservingBookmarks(
            surahNumber = surahNumber,
            ayahs = updated,
            downloadedAt = System.currentTimeMillis(),
        )
        quranDao.getAyahsForSurah(surahNumber)
    }

    private suspend fun enrichWithBengaliChain(
        surahNumber: Int,
        ayahs: List<QuranAyahEntity>,
        preferredEditionId: String,
    ): List<QuranAyahEntity> {
        val bnResult = runCatching {
            bengaliSourceChain.fetchBestForSurah(surahNumber, preferredEditionId)
        }.getOrNull() ?: return ayahs
        if (bnResult.hasAnyText) {
            attributionBySurah[surahNumber] = bnResult.attributionLabelBn
        }
        return ayahs.map { ayah ->
            val apiBn = bnResult.textByAyah[ayah.ayahNumber]?.takeIf { it.isNotBlank() }
            when {
                ayah.bengaliText.isBlank() && apiBn != null -> ayah.copy(
                    bengaliText = apiBn,
                    sourceName = bnResult.attributionLabelBn,
                )
                (preferredEditionId.startsWith("qc:") ||
                    preferredEditionId.startsWith("fw:") ||
                    preferredEditionId.startsWith("qapi:") ||
                    preferredEditionId.startsWith("ummah:")) && apiBn != null -> ayah.copy(
                    bengaliText = apiBn,
                    sourceName = bnResult.attributionLabelBn,
                )
                else -> ayah
            }
        }
    }

    /**
     * Resumable download of all 114 surahs (Arabic + Bengali + English) into Room.
     * Re-fetches any previously cached surah whose Bengali text is missing.
     * Returns actual (completed, total).
     */
    suspend fun downloadMissingSurahs(
        preferredBengaliEditionId: String? = null,
        shouldStop: () -> Boolean = { false },
        onProgress: suspend (completed: Int, total: Int, currentSurah: Int) -> Unit = { _, _, _ -> },
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        ensureSurahsSeeded()
        val chosenEdition = preferredBengaliEditionId?.takeIf { it.isNotBlank() }
            ?: runCatching { prefsRepo.getVoiceSettingsSnapshot().bengaliTranslatorId }.getOrNull()
            ?: BengaliTranslatorOption.DEFAULT_ID

        val alreadyDownloaded = quranDao.getDownloadedSurahNumbers().toMutableSet()
        // Verify already downloaded surahs actually contain Bengali text
        val trulyComplete = mutableSetOf<Int>()
        for (surah in alreadyDownloaded) {
            val cached = quranDao.getAyahsForSurah(surah)
            if (cached.isNotEmpty() && cached.none { it.bengaliText.isBlank() }) {
                trulyComplete.add(surah)
            }
        }

        var completed = trulyComplete.size
        onProgress(completed, TOTAL_SURAHS, 0)

        for (surah in 1..TOTAL_SURAHS) {
            if (shouldStop()) break
            if (surah in trulyComplete) continue
            try {
                ensureSurahLoaded(
                    surahNumber = surah,
                    forceRefresh = false,
                    preferredBengaliEditionId = chosenEdition,
                )
                val verified = quranDao.getAyahsForSurah(surah)
                if (verified.isNotEmpty()) {
                    trulyComplete.add(surah)
                    completed = trulyComplete.size
                    onProgress(completed, TOTAL_SURAHS, surah)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed downloading surah $surah: ${e.message}")
                // Continue resumable progress; do not abort the entire 114-surah batch on one hiccup
            }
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
        private const val TAG = "QuranRepository"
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
