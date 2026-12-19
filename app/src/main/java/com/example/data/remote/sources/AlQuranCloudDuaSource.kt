package com.example.data.remote.sources

import com.example.data.local.db.DuaSourceType
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException

@JsonClass(generateAdapter = true)
internal data class AlQuranCloudEnvelope(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "data") val data: List<AlQuranCloudAyahEdition>? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranCloudAyahEdition(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "numberInSurah") val numberInSurah: Int? = null,
    @Json(name = "text") val text: String? = null,
    @Json(name = "audio") val audio: String? = null,
    @Json(name = "edition") val edition: AlQuranCloudEditionMeta? = null,
    @Json(name = "surah") val surah: AlQuranCloudSurahMeta? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranCloudEditionMeta(
    @Json(name = "identifier") val identifier: String? = null,
    @Json(name = "language") val language: String? = null,
    @Json(name = "format") val format: String? = null,
    @Json(name = "englishName") val englishName: String? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranCloudSurahMeta(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "englishName") val englishName: String? = null,
)

/**
 * Fetches Quranic supplications (Arabic Uthmani, Bengali bn.bengali, English en.sahih,
 * and Mishary Alafasy audio ar.alafasy) from Al Quran Cloud.
 * Endpoint shape: /ayah/{surah}:{ayah}/editions/quran-uthmani,bn.bengali,en.sahih,ar.alafasy
 */
class AlQuranCloudDuaSource(
    private val quranRefs: List<QuranDuaRefItem>,
    private val baseUrl: String = BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.createClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : DuaSource {

    override val sourceKey: String = SOURCE_KEY
    override val sourceDisplayName: String = DISPLAY_NAME

    private val envelopeAdapter = moshi.adapter(AlQuranCloudEnvelope::class.java)

    override suspend fun fetch(): List<DuaDto> = withContext(Dispatchers.IO) {
        if (quranRefs.isEmpty()) return@withContext emptyList()
        val results = mutableListOf<DuaDto>()
        var lastError: Exception? = null
        var consecutiveFailures = 0

        for (item in quranRefs) {
            try {
                val dto = fetchOne(item)
                if (dto != null) {
                    results.add(dto)
                    consecutiveFailures = 0
                }
            } catch (e: Exception) {
                lastError = e
                consecutiveFailures++
                // Fail fast if endpoint is completely unreachable after several straight failures
                if (results.isEmpty() && consecutiveFailures >= MAX_INITIAL_FAILURES) {
                    throw lastError
                }
            }
        }
        if (results.isEmpty() && lastError != null) {
            throw lastError
        }
        results
    }

    suspend fun fetchOne(item: QuranDuaRefItem): DuaDto? = withContext(Dispatchers.IO) {
        val url = "${baseUrl.trimEnd('/')}/ayah/${item.ref}/editions/$EDITIONS"
        val raw = SourceHttpHelper.getStringWithRetry(client, url)
        parseAyahResponse(raw, item)
    }

    internal fun parseAyahResponse(rawJson: String, item: QuranDuaRefItem): DuaDto? {
        val envelope = runCatching { envelopeAdapter.fromJson(rawJson.removePrefix("\uFEFF")) }.getOrNull()
            ?: return null
        if (envelope.code != null && envelope.code != 200) return null
        val editions = envelope.data.orEmpty()
        if (editions.isEmpty()) return null

        var arabic = ""
        var bengali = ""
        var english = ""
        var audioUrl = ""
        var surahNameEn = ""

        for (ed in editions) {
            val id = ed.edition?.identifier?.trim().orEmpty()
            if (surahNameEn.isBlank()) {
                surahNameEn = ed.surah?.englishName?.trim().orEmpty()
            }
            when (id) {
                "quran-uthmani" -> arabic = ed.text?.trim().orEmpty()
                "bn.bengali" -> bengali = ed.text?.trim().orEmpty()
                "en.sahih" -> english = ed.text?.trim().orEmpty()
                "ar.alafasy" -> audioUrl = ed.audio?.trim().orEmpty()
            }
        }

        if (arabic.isBlank()) {
            throw IOException("Missing Arabic text for ${item.ref} from Al Quran Cloud")
        }

        val referenceLabel = if (surahNameEn.isNotBlank()) {
            "Surah $surahNameEn ${item.ref}"
        } else {
            "Quran ${item.ref}"
        }

        return DuaDto(
            stableKey = item.ref,
            quranRef = item.ref,
            titleBn = item.titleBn.ifBlank { "কুরআনের দোয়া (${item.ref})" },
            titleEn = item.titleEn.ifBlank { "Quranic Supplication ${item.ref}" },
            arabicText = arabic,
            bengaliMeaning = bengali,
            englishTranslation = english,
            sourceReference = referenceLabel,
            category = item.category.ifBlank { "Quranic Duas" },
            contextTags = item.tags.ifBlank { "quranic" },
            audioUrl = audioUrl,
            audioSource = if (audioUrl.isNotBlank()) "Al Quran Cloud (ar.alafasy)" else "",
            sourceName = DISPLAY_NAME,
            sourceType = DuaSourceType.AL_QURAN_CLOUD,
            remoteId = item.ref,
            isArabicFromVerifiedApi = true,
        )
    }

    companion object {
        const val SOURCE_KEY = "https://api.alquran.cloud/v1"
        const val BASE_URL = "https://api.alquran.cloud/v1"
        const val DISPLAY_NAME = "Al Quran Cloud"
        const val EDITIONS = "quran-uthmani,bn.bengali,en.sahih,ar.alafasy"
        private const val MAX_INITIAL_FAILURES = 4
    }
}
