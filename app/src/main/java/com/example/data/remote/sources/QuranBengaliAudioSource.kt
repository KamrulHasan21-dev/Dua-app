package com.example.data.remote.sources

import com.example.audio.DuaAudioResolver
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
internal data class AlQuranEditionListEnvelope(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "data") val data: List<AlQuranAudioEditionItem>? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranAudioEditionItem(
    @Json(name = "identifier") val identifier: String? = null,
    @Json(name = "language") val language: String? = null,
    @Json(name = "format") val format: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "englishName") val englishName: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranAudioSurahEnvelope(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "data") val data: AlQuranAudioSurahData? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranAudioSurahData(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "ayahs") val ayahs: List<AlQuranAudioAyahItem>? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranAudioAyahItem(
    @Json(name = "numberInSurah") val numberInSurah: Int? = null,
    @Json(name = "audio") val audio: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComRecitationsEnvelope(
    @Json(name = "recitations") val recitations: List<QuranComRecitationInfo>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComRecitationInfo(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "reciter_name") val reciterName: String? = null,
    @Json(name = "style") val style: String? = null,
    @Json(name = "translated_name") val translatedName: QuranComTranslatedName? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComTranslatedName(
    @Json(name = "name") val name: String? = null,
    @Json(name = "language_name") val languageName: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComAudioFilesEnvelope(
    @Json(name = "audio_files") val audioFiles: List<QuranComAudioFileItem>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComAudioFileItem(
    @Json(name = "verse_key") val verseKey: String? = null,
    @Json(name = "url") val url: String? = null,
)

/**
 * Checks once per surah (and caches in memory) whether a REAL Bengali translation audio edition exists:
 *  1) Primary: https://api.alquran.cloud/v1/edition?format=audio&language=bn
 *  2) Secondary: Quran.com API v4 translation/audio recitations
 * Never throws; returns empty map if no real Bengali audio exists or when offline.
 */
class QuranBengaliAudioSource(
    private val alQuranBaseUrl: String = QuranReaderApi.AL_QURAN_BASE_URL,
    private val quranComBaseUrl: String = QuranReaderApi.QURAN_COM_BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) {
    private val editionListAdapter = moshi.adapter(AlQuranEditionListEnvelope::class.java)
    private val audioSurahAdapter = moshi.adapter(AlQuranAudioSurahEnvelope::class.java)
    private val quranComRecitationsAdapter = moshi.adapter(QuranComRecitationsEnvelope::class.java)
    private val quranComAudioFilesAdapter = moshi.adapter(QuranComAudioFilesEnvelope::class.java)

    @Volatile
    private var discoveredAlQuranBnEdition: String? = null

    @Volatile
    private var alQuranEditionChecked: Boolean = false

    @Volatile
    private var discoveredQuranComBnRecitationId: Int? = null

    @Volatile
    private var quranComChecked: Boolean = false

    private val surahAudioCache = ConcurrentHashMap<Int, Map<Int, String>>()
    private val verifiedHeadCache = ConcurrentHashMap<String, Boolean>()

    private val headClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun clearCache() {
        alQuranEditionChecked = false
        discoveredAlQuranBnEdition = null
        quranComChecked = false
        discoveredQuranComBnRecitationId = null
        surahAudioCache.clear()
        verifiedHeadCache.clear()
    }

    /**
     * Verifies a Bengali audio URL with an HTTP HEAD request before choosing it.
     * Cached in memory per URL. Rejects 4xx/5xx or text/html error pages.
     */
    suspend fun verifyAudioUrlReachable(url: String): Boolean = withContext(Dispatchers.IO) {
        val clean = DuaAudioResolver.normalizeAudioUrl(url) ?: return@withContext false
        verifiedHeadCache[clean]?.let { return@withContext it }
        val ok = runCatching {
            val req = Request.Builder()
                .url(clean)
                .head()
                .build()
            headClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                contentType.isBlank() ||
                    contentType.startsWith("audio/") ||
                    contentType.contains("octet-stream") ||
                    contentType.contains("mpeg")
            }
        }.getOrDefault(false)
        verifiedHeadCache[clean] = ok
        ok
    }

    /**
     * Returns ayahNumber -> HTTPS audio URL map if a REAL Bengali translation audio exists for [surahNumber].
     * Cached per surah after the first lookup.
     */
    suspend fun getBengaliAudioUrlsForSurah(surahNumber: Int): Map<Int, String> = withContext(Dispatchers.IO) {
        if (surahNumber !in 1..114) return@withContext emptyMap()
        surahAudioCache[surahNumber]?.let { return@withContext it }

        val alQuranEdition = resolveAlQuranBengaliAudioEdition()
        if (!alQuranEdition.isNullOrBlank()) {
            val urls = fetchAlQuranSurahAudioMap(surahNumber, alQuranEdition)
            if (urls.isNotEmpty()) {
                surahAudioCache[surahNumber] = urls
                return@withContext urls
            }
        }

        val quranComId = resolveQuranComBengaliAudioRecitationId()
        if (quranComId != null) {
            val urls = fetchQuranComSurahAudioMap(surahNumber, quranComId)
            if (urls.isNotEmpty()) {
                surahAudioCache[surahNumber] = urls
                return@withContext urls
            }
        }

        surahAudioCache[surahNumber] = emptyMap()
        emptyMap()
    }

    private suspend fun resolveAlQuranBengaliAudioEdition(): String? {
        if (alQuranEditionChecked) return discoveredAlQuranBnEdition
        val url = "${alQuranBaseUrl.trimEnd('/')}/edition?format=audio&language=bn"
        val editionId = runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            parseAlQuranBengaliAudioEdition(raw)
        }.getOrNull()
        discoveredAlQuranBnEdition = editionId
        alQuranEditionChecked = true
        return editionId
    }

    private suspend fun fetchAlQuranSurahAudioMap(surahNumber: Int, editionId: String): Map<Int, String> {
        val url = "${alQuranBaseUrl.trimEnd('/')}/surah/$surahNumber/$editionId"
        return runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            parseAlQuranSurahAudioMap(raw)
        }.getOrDefault(emptyMap())
    }

    private suspend fun resolveQuranComBengaliAudioRecitationId(): Int? {
        if (quranComChecked) return discoveredQuranComBnRecitationId
        val url = "${quranComBaseUrl.trimEnd('/')}/resources/recitations?language=bn"
        val recId = runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            parseQuranComBengaliRecitationId(raw)
        }.getOrNull()
        discoveredQuranComBnRecitationId = recId
        quranComChecked = true
        return recId
    }

    private suspend fun fetchQuranComSurahAudioMap(surahNumber: Int, recitationId: Int): Map<Int, String> {
        val url = "${quranComBaseUrl.trimEnd('/')}/recitations/$recitationId/by_chapter/$surahNumber?per_page=300"
        return runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            parseQuranComAudioMap(raw)
        }.getOrDefault(emptyMap())
    }

    internal fun parseAlQuranBengaliAudioEdition(rawJson: String): String? {
        val env = runCatching {
            editionListAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return null
        if (env.code != null && env.code != 200) return null
        return env.data.orEmpty().firstOrNull { item ->
            item.format.equals("audio", ignoreCase = true) &&
                item.language.equals("bn", ignoreCase = true) &&
                !item.identifier.isNullOrBlank()
        }?.identifier?.trim()
    }

    internal fun parseAlQuranSurahAudioMap(rawJson: String): Map<Int, String> {
        val env = runCatching {
            audioSurahAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return emptyMap()
        if (env.code != null && env.code != 200) return emptyMap()
        val out = LinkedHashMap<Int, String>()
        env.data?.ayahs.orEmpty().forEach { ayah ->
            val num = ayah.numberInSurah ?: return@forEach
            val rawAudio = ayah.audio?.takeIf { it.isNotBlank() } ?: return@forEach
            val cleanUrl = DuaAudioResolver.normalizeAudioUrl(rawAudio) ?: return@forEach
            out[num] = cleanUrl
        }
        return out
    }

    internal fun parseQuranComBengaliRecitationId(rawJson: String): Int? {
        val env = runCatching {
            quranComRecitationsAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return null
        return env.recitations.orEmpty().firstOrNull { rec ->
            val name = rec.reciterName.orEmpty().lowercase()
            val style = rec.style.orEmpty().lowercase()
            val trLang = rec.translatedName?.languageName.orEmpty().lowercase()
            val isBengali = name.contains("bengali") || name.contains("bangla") ||
                style.contains("bengali") || style.contains("bangla") ||
                (trLang == "bengali" && name.contains("translation"))
            isBengali && rec.id != null
        }?.id
    }

    internal fun parseQuranComAudioMap(rawJson: String): Map<Int, String> {
        val env = runCatching {
            quranComAudioFilesAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<Int, String>()
        env.audioFiles.orEmpty().forEach { item ->
            val key = item.verseKey ?: return@forEach
            val ayahNum = key.substringAfter(':', "").toIntOrNull() ?: return@forEach
            val rawUrl = item.url?.trim().orEmpty()
            if (rawUrl.isBlank()) return@forEach
            val resolved = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                DuaAudioResolver.normalizeAudioUrl(rawUrl)
            } else {
                DuaAudioResolver.normalizeAudioUrl("https://verses.quran.com/${rawUrl.trimStart('/')}")
            } ?: return@forEach
            out[ayahNum] = resolved
        }
        return out
    }
}
