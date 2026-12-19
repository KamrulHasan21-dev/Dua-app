package com.example.data.remote.sources

import com.example.audio.DuaAudioResolver
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.prefs.BengaliTranslatorOption
import com.example.data.local.prefs.ReciterOption
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

// --- Quran API (https://quranapi.pages.dev/api/) DTOs ---

@JsonClass(generateAdapter = true)
data class QuranApiAudioEntry(
    @Json(name = "reciter") val reciter: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "originalUrl") val originalUrl: String? = null,
) {
    /** Always prefer originalUrl (everyayah.com), fall back to url (github pages). */
    fun preferredUrls(): List<String> = buildList {
        originalUrl?.trim()?.takeIf { it.isNotBlank() }?.let { DuaAudioResolver.normalizeAudioUrl(it) }?.let { add(it) }
        url?.trim()?.takeIf { it.isNotBlank() }?.let { DuaAudioResolver.normalizeAudioUrl(it) }?.let {
            if (it !in this) add(it)
        }
    }
}

@JsonClass(generateAdapter = true)
internal data class QuranApiChapterDto(
    @Json(name = "surahNo") val surahNo: Int? = null,
    @Json(name = "surahName") val surahName: String? = null,
    @Json(name = "totalAyah") val totalAyah: Int? = null,
    @Json(name = "verses") val verses: List<QuranApiVerseDto>? = null,
    // Alternative parallel-array chapter response shape used in some quranapi.pages.dev branches
    @Json(name = "arabic1") val arabic1: List<String>? = null,
    @Json(name = "arabic2") val arabic2: List<String>? = null,
    @Json(name = "bengali") val bengali: List<String>? = null,
    @Json(name = "english") val english: List<String>? = null,
    @Json(name = "audio") val audio: Map<String, QuranApiAudioEntry>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranApiVerseDto(
    @Json(name = "ayahNo") val ayahNo: Int? = null,
    @Json(name = "arabic1") val arabic1: String? = null,
    @Json(name = "arabic2") val arabic2: String? = null,
    @Json(name = "bengali") val bengali: String? = null,
    @Json(name = "english") val english: String? = null,
)

/**
 * Verified free source: Quran API (https://quranapi.pages.dev/api/)
 * - Provides Arabic + Bengali + English text (no key, no rate limit).
 * - Ayah audio (ARABIC ONLY): GET /audio/{surah}/{ayah}.json -> keys "1".."5".
 *   Always prefers `originalUrl` (everyayah.com), falls back to `url` (github pages).
 * - Does NOT provide Bengali meaning audio.
 */
class QuranApiPagesDevSource(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : BengaliMeaningSource {

    override val providerName: String = PROVIDER_NAME

    private val chapterAdapter = moshi.adapter(QuranApiChapterDto::class.java)
    private val audioMapAdapter = moshi.adapter<Map<String, QuranApiAudioEntry>>(
        Types.newParameterizedType(Map::class.java, String::class.java, QuranApiAudioEntry::class.java),
    )
    private val ayahAudioCache = ConcurrentHashMap<String, Map<String, QuranApiAudioEntry>>()

    override suspend fun listAvailableEditions(): List<BengaliTranslatorOption> = listOf(
        BengaliTranslatorOption(
            id = EDITION_ID,
            labelBn = "বাংলা অনুবাদ",
            providerName = PROVIDER_NAME,
            editionKey = "bengali",
        ),
    )

    override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? =
        withContext(Dispatchers.IO) {
            if (surahNumber !in 1..114) return@withContext null
            val url = "${baseUrl.trimEnd('/')}/$surahNumber.json"
            val raw = runCatching {
                SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 2)
            }.getOrNull() ?: return@withContext null
            val ayahs = parseChapterToAyahs(raw, surahNumber)
            val textMap = LinkedHashMap<Int, String>()
            ayahs.forEach { ayah ->
                if (ayah.bengaliText.isNotBlank()) textMap[ayah.ayahNumber] = ayah.bengaliText
            }
            if (textMap.isEmpty()) return@withContext null
            BengaliSurahResult(
                surahNumber = surahNumber,
                textByAyah = textMap,
                audioUrlByAyah = emptyMap(), // Arabic only — never Bengali audio
                translatorName = "বাংলা অনুবাদ",
                providerName = PROVIDER_NAME,
                editionId = EDITION_ID,
            )
        }

    suspend fun fetchFullSurahAyahs(surahNumber: Int): List<QuranAyahEntity> = withContext(Dispatchers.IO) {
        if (surahNumber !in 1..114) return@withContext emptyList()
        val url = "${baseUrl.trimEnd('/')}/$surahNumber.json"
        val raw = runCatching {
            SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 2)
        }.getOrNull() ?: return@withContext emptyList()
        parseChapterToAyahs(raw, surahNumber)
    }

    /**
     * Fetches GET /audio/{surah}/{ayah}.json (ARABIC ONLY) and returns reciterId -> entry map.
     * Cached in memory per (surah, ayah).
     */
    suspend fun fetchAyahArabicAudioMap(
        surahNumber: Int,
        ayahNumber: Int,
    ): Map<String, QuranApiAudioEntry> = withContext(Dispatchers.IO) {
        if (surahNumber !in 1..114 || ayahNumber < 1) return@withContext emptyMap()
        val key = "$surahNumber:$ayahNumber"
        ayahAudioCache[key]?.let { return@withContext it }
        val url = "${baseUrl.trimEnd('/')}/audio/$surahNumber/$ayahNumber.json"
        val parsed = runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            parseAyahAudioJson(raw)
        }.getOrDefault(emptyMap())
        if (parsed.isNotEmpty()) {
            ayahAudioCache[key] = parsed
        }
        parsed
    }

    /**
     * Returns ordered Arabic fallback URLs for [reciterId]:
     *   1. originalUrl (everyayah.com)
     *   2. url (github pages)
     */
    suspend fun resolveArabicFallbackUrlsForAyah(
        surahNumber: Int,
        ayahNumber: Int,
        reciterId: String,
    ): List<String> {
        val map = fetchAyahArabicAudioMap(surahNumber, ayahNumber)
        if (map.isEmpty()) return emptyList()
        val reciterKey = mapReciterEditionToQuranApiKey(reciterId)
        val entry = map[reciterKey] ?: map["1"] ?: map.values.firstOrNull()
        return entry?.preferredUrls().orEmpty()
    }

    internal fun parseAyahAudioJson(rawJson: String): Map<String, QuranApiAudioEntry> {
        return runCatching {
            audioMapAdapter.fromJson(rawJson.removePrefix("\uFEFF")).orEmpty()
        }.getOrDefault(emptyMap())
            .filterValues { !it.originalUrl.isNullOrBlank() || !it.url.isNullOrBlank() }
    }

    internal fun parseChapterToAyahs(rawJson: String, surahNumber: Int): List<QuranAyahEntity> {
        val dto = runCatching {
            chapterAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return emptyList()

        // Shape 1: verses array of objects
        val verseItems = dto.verses.orEmpty()
        if (verseItems.isNotEmpty()) {
            return verseItems.mapNotNull { v ->
                val num = v.ayahNo ?: return@mapNotNull null
                val arabic = v.arabic1?.trim().takeUnless { it.isNullOrBlank() }
                    ?: v.arabic2?.trim().orEmpty()
                if (arabic.isBlank()) return@mapNotNull null
                QuranAyahEntity(
                    surahNumber = surahNumber,
                    ayahNumber = num,
                    globalNumber = 0,
                    arabicText = arabic,
                    bengaliText = v.bengali?.trim().orEmpty(),
                    englishText = v.english?.trim().orEmpty(),
                    juz = 1,
                    page = 1,
                    audioUrl = "",
                    isBookmarked = false,
                    sourceName = "বাংলা অনুবাদ ($PROVIDER_NAME)",
                )
            }.sortedBy { it.ayahNumber }
        }

        // Shape 2: parallel arrays arabic1 / bengali / english
        val arabicList = dto.arabic1 ?: dto.arabic2 ?: return emptyList()
        val bnList = dto.bengali.orEmpty()
        val enList = dto.english.orEmpty()
        return arabicList.mapIndexedNotNull { idx, rawAr ->
            val arabic = rawAr.trim()
            if (arabic.isBlank()) return@mapIndexedNotNull null
            QuranAyahEntity(
                surahNumber = surahNumber,
                ayahNumber = idx + 1,
                globalNumber = 0,
                arabicText = arabic,
                bengaliText = bnList.getOrNull(idx)?.trim().orEmpty(),
                englishText = enList.getOrNull(idx)?.trim().orEmpty(),
                juz = 1,
                page = 1,
                audioUrl = "",
                isBookmarked = false,
                sourceName = "বাংলা অনুবাদ ($PROVIDER_NAME)",
            )
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://quranapi.pages.dev/api"
        const val PROVIDER_NAME = "Quran API"
        const val EDITION_ID = "qapi:bengali"

        /**
         * Maps unified reciter IDs to Quran API keys:
         * 1 = Alafasy, 2 = Abu Bakr Al Shatri, 3 = Nasser Al Qatami, 4 = Yasser Al Dosari, 5 = Hani Ar Rifai.
         */
        fun mapReciterEditionToQuranApiKey(editionId: String): String = when (editionId) {
            "ar.alafasy", "qapi.1" -> "1"
            "ar.abubakralshatri", "qapi.2" -> "2"
            "ar.nasseralqatami", "qapi.3" -> "3"
            "ar.yasseraldosari", "qapi.4" -> "4"
            "ar.haniarrifai", "qapi.5" -> "5"
            else -> "1"
        }

        val RECITERS: List<ReciterOption> = listOf(
            ReciterOption("ar.alafasy", "মিশারি রশিদ আল-আফাসি", "Mishary Rashid Alafasy"),
            ReciterOption("ar.abubakralshatri", "আবু বকর আশ-শাতরি", "Abu Bakr Al Shatri"),
            ReciterOption("ar.nasseralqatami", "নাসের আল-কাতামি", "Nasser Al Qatami"),
            ReciterOption("ar.yasseraldosari", "ইয়াসের আল-দোসারি", "Yasser Al Dosari"),
            ReciterOption("ar.haniarrifai", "হানি আর-রিফাই", "Hani Ar Rifai"),
        )
    }
}

// --- UmmahAPI (https://ummahapi.com/api/quran/surah/{n}?translation=bengali) DTOs ---

@JsonClass(generateAdapter = true)
internal data class UmmahQuranSurahEnvelope(
    @Json(name = "data") val data: UmmahQuranSurahData? = null,
    @Json(name = "ayahs") val ayahs: List<UmmahQuranAyahDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class UmmahQuranSurahData(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "englishName") val englishName: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "ayahs") val ayahs: List<UmmahQuranAyahDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class UmmahQuranAyahDto(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "numberInSurah") val numberInSurah: Int? = null,
    @Json(name = "text") val text: String? = null,
    @Json(name = "translation") val translation: String? = null,
    @Json(name = "juz") val juz: Int? = null,
    @Json(name = "page") val page: Int? = null,
    @Json(name = "audio") val audio: String? = null,
)

/**
 * Verified free source: UmmahAPI (https://ummahapi.com/api/quran/surah/{n}?translation=bengali)
 * - 12 translations incl. Bengali (`translation=bengali`), no key required.
 * - Arabic audio only — does NOT provide Bengali meaning audio.
 */
class UmmahApiQuranSource(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : BengaliMeaningSource {

    override val providerName: String = PROVIDER_NAME

    private val envelopeAdapter = moshi.adapter(UmmahQuranSurahEnvelope::class.java)

    override suspend fun listAvailableEditions(): List<BengaliTranslatorOption> = listOf(
        BengaliTranslatorOption(
            id = EDITION_ID,
            labelBn = "বাংলা অনুবাদ",
            providerName = PROVIDER_NAME,
            editionKey = "bengali",
        ),
    )

    override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? =
        withContext(Dispatchers.IO) {
            if (surahNumber !in 1..114) return@withContext null
            val url = "${baseUrl.trimEnd('/')}/api/quran/surah/$surahNumber?translation=bengali"
            val raw = runCatching {
                SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 2)
            }.getOrNull() ?: return@withContext null
            val ayahs = parseSurahResponse(raw, surahNumber)
            val textMap = LinkedHashMap<Int, String>()
            ayahs.forEach { a ->
                if (a.bengaliText.isNotBlank()) textMap[a.ayahNumber] = a.bengaliText
            }
            if (textMap.isEmpty()) return@withContext null
            BengaliSurahResult(
                surahNumber = surahNumber,
                textByAyah = textMap,
                audioUrlByAyah = emptyMap(), // Arabic only — never Bengali audio
                translatorName = "বাংলা অনুবাদ",
                providerName = PROVIDER_NAME,
                editionId = EDITION_ID,
            )
        }

    suspend fun fetchFullSurahAyahs(surahNumber: Int): List<QuranAyahEntity> = withContext(Dispatchers.IO) {
        if (surahNumber !in 1..114) return@withContext emptyList()
        val url = "${baseUrl.trimEnd('/')}/api/quran/surah/$surahNumber?translation=bengali"
        val raw = runCatching {
            SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 2)
        }.getOrNull() ?: return@withContext emptyList()
        parseSurahResponse(raw, surahNumber)
    }

    internal fun parseSurahResponse(rawJson: String, surahNumber: Int): List<QuranAyahEntity> {
        val env = runCatching {
            envelopeAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return emptyList()
        val list = env.data?.ayahs ?: env.ayahs ?: return emptyList()
        return list.mapIndexedNotNull { idx, dto ->
            val ayahNum = dto.numberInSurah ?: (idx + 1)
            val arabic = dto.text?.trim().orEmpty()
            val bn = dto.translation?.trim().orEmpty()
            if (arabic.isBlank() && bn.isBlank()) return@mapIndexedNotNull null
            QuranAyahEntity(
                surahNumber = surahNumber,
                ayahNumber = ayahNum,
                globalNumber = (dto.number ?: 0).coerceAtLeast(0),
                arabicText = arabic,
                bengaliText = bn,
                englishText = "",
                juz = (dto.juz ?: 1).coerceIn(1, 30),
                page = (dto.page ?: 1).coerceAtLeast(1),
                audioUrl = dto.audio?.let { DuaAudioResolver.normalizeAudioUrl(it) }.orEmpty(),
                isBookmarked = false,
                sourceName = "বাংলা অনুবাদ ($PROVIDER_NAME)",
            )
        }.sortedBy { it.ayahNumber }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://ummahapi.com"
        const val PROVIDER_NAME = "UmmahAPI"
        const val EDITION_ID = "ummah:bengali"
    }
}

// --- MP3Quran (https://www.mp3quran.net/api/_arabic.json & _bengali.json) ---
// NOTE: One ARABIC recitation file per SURAH ({Server}/{surah3}.mp3). NOT Bengali audio, NOT per ayah.

@JsonClass(generateAdapter = true)
internal data class Mp3QuranEnvelope(
    @Json(name = "reciters") val reciters: List<Mp3QuranReciterDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class Mp3QuranReciterDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "Server") val serverCap: String? = null,
    @Json(name = "server") val serverLow: String? = null,
    @Json(name = "rewaya") val rewaya: String? = null,
    @Json(name = "count") val count: String? = null,
)

data class Mp3QuranReciter(
    val id: String,
    val nameAr: String,
    val nameBn: String,
    val serverUrl: String,
    val rewaya: String,
) {
    val displayLabel: String get() = nameBn.ifBlank { nameAr }

    fun buildSurahUrl(surahNumber: Int): String? {
        if (surahNumber !in 1..114 || serverUrl.isBlank()) return null
        val surah3 = String.format(Locale.US, "%03d", surahNumber)
        val cleanBase = serverUrl.trim().trimEnd('/')
        return DuaAudioResolver.normalizeAudioUrl("$cleanBase/$surah3.mp3")
    }
}

class Mp3QuranSource(
    private val arabicApiUrl: String = ARABIC_API_URL,
    private val bengaliApiUrl: String = BENGALI_API_URL,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) {
    private val adapter = moshi.adapter(Mp3QuranEnvelope::class.java)

    @Volatile
    private var cachedReciters: List<Mp3QuranReciter>? = null

    suspend fun fetchReciters(forceRefresh: Boolean = false): List<Mp3QuranReciter> = withContext(Dispatchers.IO) {
        if (!forceRefresh) cachedReciters?.let { return@withContext it }
        val arRaw = runCatching { SourceHttpHelper.getStringWithRetry(client, arabicApiUrl, maxAttempts = 1) }.getOrNull()
        val bnRaw = runCatching { SourceHttpHelper.getStringWithRetry(client, bengaliApiUrl, maxAttempts = 1) }.getOrNull()
        val merged = parseAndMerge(arRaw, bnRaw)
        if (merged.isNotEmpty()) {
            cachedReciters = merged
        }
        merged
    }

    internal fun parseAndMerge(arabicJson: String?, bengaliJson: String?): List<Mp3QuranReciter> {
        val arEnv = arabicJson?.let {
            runCatching { adapter.fromJson(it.removePrefix("\uFEFF")) }.getOrNull()
        }
        val bnEnv = bengaliJson?.let {
            runCatching { adapter.fromJson(it.removePrefix("\uFEFF")) }.getOrNull()
        }
        val bnNamesById = bnEnv?.reciters.orEmpty()
            .mapNotNull { dto ->
                val id = dto.id?.trim().takeUnless { it.isNullOrBlank() } ?: return@mapNotNull null
                val name = dto.name?.trim().takeUnless { it.isNullOrBlank() } ?: return@mapNotNull null
                id to name
            }
            .toMap()

        val primary = arEnv?.reciters.orEmpty().ifEmpty { bnEnv?.reciters.orEmpty() }
        return primary.mapNotNull { dto ->
            val id = dto.id?.trim().takeUnless { it.isNullOrBlank() } ?: return@mapNotNull null
            val rawServer = dto.serverCap?.trim().takeUnless { it.isNullOrBlank() }
                ?: dto.serverLow?.trim().orEmpty()
            if (rawServer.isBlank()) return@mapNotNull null
            val nameAr = dto.name?.trim().orEmpty()
            val nameBn = bnNamesById[id].orEmpty()
            Mp3QuranReciter(
                id = id,
                nameAr = nameAr,
                nameBn = nameBn,
                serverUrl = DuaAudioResolver.normalizeAudioUrl(rawServer) ?: return@mapNotNull null,
                rewaya = dto.rewaya?.trim().orEmpty(),
            )
        }
    }

    companion object {
        const val ARABIC_API_URL = "https://www.mp3quran.net/api/_arabic.json"
        const val BENGALI_API_URL = "https://www.mp3quran.net/api/_bengali.json"
    }
}
