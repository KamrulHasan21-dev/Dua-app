package com.example.data.remote.sources

import android.util.Log
import com.example.audio.DuaAudioResolver
import com.example.data.local.prefs.BengaliTranslatorOption
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap

/**
 * Result returned by any [BengaliMeaningSource] for a single surah.
 * Contains per-ayah Bengali text, optional REAL Bengali audio URLs, and attribution metadata.
 */
data class BengaliSurahResult(
    val surahNumber: Int,
    val textByAyah: Map<Int, String>,
    val audioUrlByAyah: Map<Int, String>,
    val translatorName: String,
    val providerName: String,
    val editionId: String,
) {
    val hasAnyText: Boolean get() = textByAyah.values.any { it.isNotBlank() }
    val hasRealAudio: Boolean get() = audioUrlByAyah.isNotEmpty()
    val attributionLabelBn: String
        get() = if (translatorName.isNotBlank()) "$translatorName ($providerName)" else providerName
}

/**
 * Unified interface for free, documented public Quran API providers supplying Bengali translation
 * text and, when available, real Bengali audio URLs.
 */
interface BengaliMeaningSource {
    val providerName: String
    suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String? = null): BengaliSurahResult?
    suspend fun listAvailableEditions(): List<BengaliTranslatorOption> = emptyList()
}

// --- Defensive Moshi DTOs ---

@JsonClass(generateAdapter = true)
internal data class AlQuranBnSurahTextEnvelope(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "data") val data: AlQuranBnSurahTextData? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranBnSurahTextData(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "edition") val edition: AlQuranCloudEditionMeta? = null,
    @Json(name = "ayahs") val ayahs: List<AlQuranSurahAyahDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComTranslationsListEnvelope(
    @Json(name = "translations") val translations: List<QuranComTranslationResource>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComTranslationResource(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "author_name") val authorName: String? = null,
    @Json(name = "language_name") val languageName: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComChapterTranslationsEnvelope(
    @Json(name = "translations") val translations: List<QuranComVerseTranslationItem>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComVerseTranslationItem(
    @Json(name = "resource_id") val resourceId: Int? = null,
    @Json(name = "text") val text: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class FawazChapterEnvelope(
    @Json(name = "chapter") val chapter: List<FawazVerseItem>? = null,
    @Json(name = "verses") val verses: List<FawazVerseItem>? = null,
)

@JsonClass(generateAdapter = true)
internal data class FawazVerseItem(
    @Json(name = "chapter") val chapter: Int? = null,
    @Json(name = "verse") val verse: Int? = null,
    @Json(name = "text") val text: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranJsonRisanbChapterEnvelope(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "verses") val verses: List<QuranJsonRisanbVerseItem>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranJsonRisanbVerseItem(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "translation") val translation: String? = null,
)

/**
 * Provider (a): Al Quran Cloud (https://api.alquran.cloud/v1)
 * - Bengali text editions: bn.bengali (Muhiuddin Khan), bn.hoque (Zohurul Hoque if present),
 *   plus dynamic discovery from /v1/edition?language=bn.
 * - Real Bengali audio editions discovered at runtime via /v1/edition?format=audio&language=bn.
 */
class AlQuranCloudBengaliMeaningSource(
    private val baseUrl: String = QuranReaderApi.AL_QURAN_BASE_URL,
    private val audioSource: QuranBengaliAudioSource = QuranBengaliAudioSource(alQuranBaseUrl = baseUrl),
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : BengaliMeaningSource {
    override val providerName: String = "Al Quran Cloud"

    private val textSurahAdapter = moshi.adapter(AlQuranBnSurahTextEnvelope::class.java)
    private val editionListAdapter = moshi.adapter(AlQuranEditionListEnvelope::class.java)

    @Volatile
    private var cachedEditions: List<BengaliTranslatorOption>? = null

    override suspend fun listAvailableEditions(): List<BengaliTranslatorOption> = withContext(Dispatchers.IO) {
        cachedEditions?.let { return@withContext it }
        val url = "${baseUrl.trimEnd('/')}/edition?format=text&language=bn"
        val discovered = runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            parseTextEditions(raw)
        }.getOrDefault(emptyList())
        val fallback = BengaliTranslatorOption.DEFAULTS.filter { it.providerName == providerName }
        val merged = (discovered + fallback).distinctBy { it.id }
        cachedEditions = merged
        merged
    }

    override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? =
        withContext(Dispatchers.IO) {
            val candidates = buildList {
                if (!preferredEditionId.isNullOrBlank() &&
                    !preferredEditionId.startsWith("qc:") &&
                    !preferredEditionId.startsWith("fw:")
                ) {
                    add(preferredEditionId)
                }
                add("bn.bengali")
                add("bn.hoque")
            }.distinct()

            var foundText: Pair<Map<Int, String>, BengaliTranslatorOption>? = null
            for (editionKey in candidates) {
                val url = "${baseUrl.trimEnd('/')}/surah/$surahNumber/$editionKey"
                val parsed = runCatching {
                    val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
                    parseSurahText(raw, editionKey)
                }.getOrNull()
                if (parsed != null && parsed.first.isNotEmpty()) {
                    foundText = parsed
                    break
                }
            }

            val audioUrls = runCatching {
                audioSource.getBengaliAudioUrlsForSurah(surahNumber)
            }.getOrDefault(emptyMap())

            if (foundText == null && audioUrls.isEmpty()) return@withContext null
            val opt = foundText?.second ?: BengaliTranslatorOption.byId(preferredEditionId)
            BengaliSurahResult(
                surahNumber = surahNumber,
                textByAyah = foundText?.first.orEmpty(),
                audioUrlByAyah = audioUrls,
                translatorName = opt.labelBn,
                providerName = providerName,
                editionId = opt.id,
            )
        }

    internal fun parseTextEditions(rawJson: String): List<BengaliTranslatorOption> {
        val env = runCatching { editionListAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return emptyList()
        if (env.code != null && env.code != 200) return emptyList()
        return env.data.orEmpty().mapNotNull { item ->
            val id = item.identifier?.trim().orEmpty()
            if (id.isBlank() || !item.language.equals("bn", ignoreCase = true)) return@mapNotNull null
            if (!item.format.equals("text", ignoreCase = true)) return@mapNotNull null
            val label = when (id) {
                "bn.bengali" -> "মুহিউদ্দীন খান"
                "bn.hoque" -> "জহুরুল হক"
                else -> item.englishName?.trim().takeUnless { it.isNullOrBlank() } ?: id
            }
            BengaliTranslatorOption(id = id, labelBn = label, providerName = providerName, editionKey = id)
        }
    }

    internal fun parseSurahText(rawJson: String, editionKey: String): Pair<Map<Int, String>, BengaliTranslatorOption>? {
        val env = runCatching { textSurahAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return null
        if (env.code != null && env.code != 200) return null
        val map = LinkedHashMap<Int, String>()
        env.data?.ayahs.orEmpty().forEach { dto ->
            val num = dto.numberInSurah ?: return@forEach
            val text = dto.text?.trim().orEmpty()
            if (text.isNotBlank()) map[num] = text
        }
        if (map.isEmpty()) return null
        val label = when (editionKey) {
            "bn.bengali" -> "মুহিউদ্দীন খান"
            "bn.hoque" -> "জহুরুল হক"
            else -> env.data?.edition?.englishName?.trim().takeUnless { it.isNullOrBlank() } ?: editionKey
        }
        return map to BengaliTranslatorOption(
            id = editionKey,
            labelBn = label,
            providerName = providerName,
            editionKey = editionKey,
        )
    }
}

/**
 * Provider (b): Quran.com API v4 (https://api.quran.com/api/v4)
 * - Lists Bengali translations from /resources/translations?language=bn
 * - Fetches chapter translation via /verses/by_chapter/{n}?translations={id}&per_page=300
 * - Checks /resources/recitations?language=bn for any real Bengali translation audio.
 */
class QuranComBengaliMeaningSource(
    private val baseUrl: String = QuranReaderApi.QURAN_COM_BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : BengaliMeaningSource {
    override val providerName: String = "Quran.com"

    private val translationsListAdapter = moshi.adapter(QuranComTranslationsListEnvelope::class.java)
    private val chapterAdapter = moshi.adapter(QuranComChapterEnvelope::class.java)
    private val recitationsAdapter = moshi.adapter(QuranComRecitationsEnvelope::class.java)
    private val audioFilesAdapter = moshi.adapter(QuranComAudioFilesEnvelope::class.java)

    @Volatile
    private var cachedEditions: List<BengaliTranslatorOption>? = null

    @Volatile
    private var bnRecitationIdChecked = false

    @Volatile
    private var bnRecitationId: Int? = null

    override suspend fun listAvailableEditions(): List<BengaliTranslatorOption> = withContext(Dispatchers.IO) {
        cachedEditions?.let { return@withContext it }
        val url = "${baseUrl.trimEnd('/')}/resources/translations?language=bn"
        val discovered = runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            parseTranslationResources(raw)
        }.getOrDefault(emptyList())
        val fallback = BengaliTranslatorOption.DEFAULTS.filter { it.providerName == providerName }
        val merged = (discovered + fallback).distinctBy { it.id }
        cachedEditions = merged
        merged
    }

    override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? =
        withContext(Dispatchers.IO) {
            val candidates = buildList {
                if (!preferredEditionId.isNullOrBlank() && preferredEditionId.startsWith("qc:")) {
                    preferredEditionId.removePrefix("qc:").toIntOrNull()?.let { add(it) }
                }
                add(161)
                add(162)
                add(163)
            }.distinct()

            var textByAyah: Map<Int, String> = emptyMap()
            var usedId = 161
            for (trId in candidates) {
                val url = "${baseUrl.trimEnd('/')}/verses/by_chapter/$surahNumber" +
                    "?language=bn&words=false&translations=$trId&per_page=300"
                val parsed = runCatching {
                    val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
                    parseChapterTranslations(raw, trId)
                }.getOrDefault(emptyMap())
                if (parsed.isNotEmpty()) {
                    textByAyah = parsed
                    usedId = trId
                    break
                }
            }

            val recId = resolveBengaliRecitationId()
            val audioByAyah = if (recId != null) {
                val url = "${baseUrl.trimEnd('/')}/recitations/$recId/by_chapter/$surahNumber?per_page=300"
                runCatching {
                    val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
                    parseAudioFiles(raw)
                }.getOrDefault(emptyMap())
            } else emptyMap()

            if (textByAyah.isEmpty() && audioByAyah.isEmpty()) return@withContext null
            val opt = BengaliTranslatorOption.byId("qc:$usedId")
            BengaliSurahResult(
                surahNumber = surahNumber,
                textByAyah = textByAyah,
                audioUrlByAyah = audioByAyah,
                translatorName = opt.labelBn,
                providerName = providerName,
                editionId = "qc:$usedId",
            )
        }

    private suspend fun resolveBengaliRecitationId(): Int? {
        if (bnRecitationIdChecked) return bnRecitationId
        val url = "${baseUrl.trimEnd('/')}/resources/recitations?language=bn"
        bnRecitationId = runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            val env = recitationsAdapter.fromJson(raw.removePrefix("\uFEFF"))
            env?.recitations.orEmpty().firstOrNull { rec ->
                val name = rec.reciterName.orEmpty().lowercase()
                val style = rec.style.orEmpty().lowercase()
                val trLang = rec.translatedName?.languageName.orEmpty().lowercase()
                (name.contains("bengali") || name.contains("bangla") ||
                    style.contains("bengali") || style.contains("bangla") ||
                    (trLang == "bengali" && name.contains("translation"))) && rec.id != null
            }?.id
        }.getOrNull()
        bnRecitationIdChecked = true
        return bnRecitationId
    }

    internal fun parseTranslationResources(rawJson: String): List<BengaliTranslatorOption> {
        val env = runCatching { translationsListAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return emptyList()
        return env.translations.orEmpty().mapNotNull { item ->
            val id = item.id ?: return@mapNotNull null
            if (!item.languageName.equals("bengali", ignoreCase = true) &&
                !item.languageName.equals("bn", ignoreCase = true)
            ) return@mapNotNull null
            val name = item.authorName?.trim().takeUnless { it.isNullOrBlank() }
                ?: item.name?.trim().takeUnless { it.isNullOrBlank() }
                ?: "অনুবাদ #$id"
            BengaliTranslatorOption(
                id = "qc:$id",
                labelBn = name,
                providerName = providerName,
                editionKey = id.toString(),
            )
        }
    }

    internal fun parseChapterTranslations(rawJson: String, resourceId: Int): Map<Int, String> {
        val env = runCatching { chapterAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return emptyMap()
        val out = LinkedHashMap<Int, String>()
        env.verses.orEmpty().forEach { verse ->
            val ayahNum = verse.verseNumber ?: return@forEach
            val tr = verse.translations.orEmpty()
                .firstOrNull { it.resourceId == resourceId || it.resourceId == null }
                ?: verse.translations.orEmpty().firstOrNull()
            val cleaned = QuranReaderApi.stripHtmlFootnotes(tr?.text.orEmpty())
            if (cleaned.isNotBlank()) out[ayahNum] = cleaned
        }
        return out
    }

    internal fun parseAudioFiles(rawJson: String): Map<Int, String> {
        val env = runCatching { audioFilesAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return emptyMap()
        val out = LinkedHashMap<Int, String>()
        env.audioFiles.orEmpty().forEach { item ->
            val ayahNum = item.verseKey?.substringAfter(':', "")?.toIntOrNull() ?: return@forEach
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

/**
 * Provider (c): fawazahmed0/quran-api static JSON via jsDelivr CDN
 * Verified editions: ben-muhiuddinkhan, ben-zohurulhoque
 * Endpoint: https://cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1/editions/{edition}/{surah}.json
 */
class FawazAhmedBengaliMeaningSource(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : BengaliMeaningSource {
    override val providerName: String = "fawazahmed0"

    private val chapterAdapter = moshi.adapter(FawazChapterEnvelope::class.java)

    override suspend fun listAvailableEditions(): List<BengaliTranslatorOption> =
        BengaliTranslatorOption.DEFAULTS.filter { it.providerName == providerName }

    override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? =
        withContext(Dispatchers.IO) {
            val candidates = buildList {
                if (!preferredEditionId.isNullOrBlank() && preferredEditionId.startsWith("fw:")) {
                    add(preferredEditionId.removePrefix("fw:"))
                }
                add("ben-muhiuddinkhan")
                add("ben-zohurulhoque")
            }.distinct()

            for (edition in candidates) {
                val url = "${baseUrl.trimEnd('/')}/editions/$edition/$surahNumber.json"
                val parsed = runCatching {
                    val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
                    parseChapterJson(raw)
                }.getOrDefault(emptyMap())
                if (parsed.isNotEmpty()) {
                    val opt = BengaliTranslatorOption.byId("fw:$edition")
                    return@withContext BengaliSurahResult(
                        surahNumber = surahNumber,
                        textByAyah = parsed,
                        audioUrlByAyah = emptyMap(),
                        translatorName = opt.labelBn,
                        providerName = providerName,
                        editionId = "fw:$edition",
                    )
                }
            }
            null
        }

    internal fun parseChapterJson(rawJson: String): Map<Int, String> {
        val env = runCatching { chapterAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return emptyMap()
        val list = env.chapter ?: env.verses ?: emptyList()
        val out = LinkedHashMap<Int, String>()
        list.forEach { item ->
            val num = item.verse ?: return@forEach
            val text = item.text?.trim().orEmpty()
            if (text.isNotBlank()) out[num] = text
        }
        return out
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://cdn.jsdelivr.net/gh/fawazahmed0/quran-api@1"
    }
}

/**
 * Provider for https://quran-json.risanb.com static JSON Bengali translations:
 *  - bn-zakaria (Abu Bakr Zakaria)
 *  - bn-rwwad (Rowwad Translation Center)
 * Note: quran-json hosts Bengali TEXT translations and Arabic reciter URL templates only (no Bengali audio MP3s).
 */
class QuranJsonRisanbSource(
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : BengaliMeaningSource {
    override val providerName: String = PROVIDER_NAME

    private val chapterAdapter = moshi.adapter(QuranJsonRisanbChapterEnvelope::class.java)

    override suspend fun listAvailableEditions(): List<BengaliTranslatorOption> =
        BengaliTranslatorOption.DEFAULTS.filter { it.providerName == PROVIDER_NAME }

    override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? =
        withContext(Dispatchers.IO) {
            if (surahNumber !in 1..114) return@withContext null
            val candidates = buildList {
                if (!preferredEditionId.isNullOrBlank() && preferredEditionId.startsWith("rj:")) {
                    add(preferredEditionId.removePrefix("rj:"))
                }
                add("bn-zakaria")
                add("bn-rwwad")
            }.distinct()

            for (slug in candidates) {
                val url = "${baseUrl.trimEnd('/')}/translations/$slug/chapters/$surahNumber.json"
                val parsed = runCatching {
                    val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
                    parseChapterJson(raw)
                }.getOrDefault(emptyMap())
                if (parsed.isNotEmpty()) {
                    val opt = BengaliTranslatorOption.byId("rj:$slug")
                    return@withContext BengaliSurahResult(
                        surahNumber = surahNumber,
                        textByAyah = parsed,
                        audioUrlByAyah = emptyMap(),
                        translatorName = opt.labelBn,
                        providerName = PROVIDER_NAME,
                        editionId = "rj:$slug",
                    )
                }
            }
            null
        }

    internal fun parseChapterJson(rawJson: String): Map<Int, String> {
        val env = runCatching { chapterAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return emptyMap()
        val out = LinkedHashMap<Int, String>()
        env.verses.orEmpty().forEach { item ->
            val num = item.id ?: return@forEach
            val text = item.translation?.trim().orEmpty()
            if (text.isNotBlank()) out[num] = text
        }
        return out
    }

    companion object {
        const val PROVIDER_NAME = "quran-json"
        const val DEFAULT_BASE_URL = "https://quran-json.risanb.com"
    }
}

/**
 * Coordinates the provider chain (Al Quran Cloud -> Quran API -> UmmahAPI -> quran-json -> Quran.com v4 -> fawazahmed0 jsDelivr).
 * - Prioritizes the user's selected translator edition's provider first.
 * - Always prefers REAL Bengali audio from ANY provider in the chain over TTS.
 * - Caches winning result per (surahNumber, preferredEditionId) in memory.
 */
class BengaliMeaningSourceChain(
    private val sources: List<BengaliMeaningSource> = listOf(
        AlQuranCloudBengaliMeaningSource(),
        QuranApiPagesDevSource(),
        UmmahApiQuranSource(),
        QuranJsonRisanbSource(),
        QuranComBengaliMeaningSource(),
        FawazAhmedBengaliMeaningSource(),
    ),
) {
    private val cache = ConcurrentHashMap<String, BengaliSurahResult>()

    fun clearCache() {
        cache.clear()
    }

    suspend fun fetchBestForSurah(
        surahNumber: Int,
        preferredEditionId: String? = BengaliTranslatorOption.DEFAULT_ID,
    ): BengaliSurahResult? {
        if (surahNumber !in 1..114) return null
        val cacheKey = "${surahNumber}_${preferredEditionId.orEmpty()}"
        cache[cacheKey]?.let { return it }

        val ordered = orderSourcesForPreference(preferredEditionId)
        var bestTextResult: BengaliSurahResult? = null
        var realAudioResult: BengaliSurahResult? = null

        for (source in ordered) {
            val res = runCatching { source.fetchSurah(surahNumber, preferredEditionId) }.getOrNull()
            if (res == null) {
                logDebug("Provider ${source.providerName} returned null for surah=$surahNumber")
                continue
            }
            if (bestTextResult == null && res.hasAnyText) {
                bestTextResult = res
            }
            if (realAudioResult == null && res.hasRealAudio) {
                realAudioResult = res
            }
            if (bestTextResult != null && realAudioResult != null) break
        }

        val combined = when {
            bestTextResult != null && realAudioResult != null -> bestTextResult.copy(
                audioUrlByAyah = realAudioResult.audioUrlByAyah,
            )
            bestTextResult != null -> bestTextResult
            realAudioResult != null -> realAudioResult
            else -> null
        }

        if (combined != null) {
            cache[cacheKey] = combined
            logDebug(
                "Resolved surah=$surahNumber via ${combined.providerName}/${combined.editionId} " +
                    "textCount=${combined.textByAyah.size} realAudioCount=${combined.audioUrlByAyah.size}",
            )
        }
        return combined
    }

    suspend fun listAllAvailableEditions(): List<BengaliTranslatorOption> {
        val out = ArrayList<BengaliTranslatorOption>()
        sources.forEach { src ->
            runCatching { out.addAll(src.listAvailableEditions()) }
        }
        out.addAll(BengaliTranslatorOption.DEFAULTS)
        return out.distinctBy { it.id }
    }

    private fun orderSourcesForPreference(preferredEditionId: String?): List<BengaliMeaningSource> {
        val preferredProvider = when {
            preferredEditionId.isNullOrBlank() -> null
            preferredEditionId.startsWith("qapi:") -> QuranApiPagesDevSource.PROVIDER_NAME
            preferredEditionId.startsWith("ummah:") -> UmmahApiQuranSource.PROVIDER_NAME
            preferredEditionId.startsWith("rj:") -> QuranJsonRisanbSource.PROVIDER_NAME
            preferredEditionId.startsWith("qc:") -> "Quran.com"
            preferredEditionId.startsWith("fw:") -> "fawazahmed0"
            else -> "Al Quran Cloud"
        } ?: return sources
        return sources.sortedBy { if (it.providerName == preferredProvider) 0 else 1 }
    }

    private fun logDebug(msg: String) {
        runCatching { Log.d(TAG, msg) }
    }

    companion object {
        private const val TAG = "BengaliMeaning"
    }
}
