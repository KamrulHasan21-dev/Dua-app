package com.example.data.remote.sources

import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.prefs.ReciterOption
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.IOException

@JsonClass(generateAdapter = true)
internal data class AlQuranSurahEnvelope(
    @Json(name = "code") val code: Int? = null,
    @Json(name = "status") val status: String? = null,
    @Json(name = "data") val data: List<AlQuranSurahEditionDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranSurahEditionDto(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "englishName") val englishName: String? = null,
    @Json(name = "edition") val edition: AlQuranCloudEditionMeta? = null,
    @Json(name = "ayahs") val ayahs: List<AlQuranSurahAyahDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class AlQuranSurahAyahDto(
    @Json(name = "number") val number: Int? = null,
    @Json(name = "numberInSurah") val numberInSurah: Int? = null,
    @Json(name = "text") val text: String? = null,
    @Json(name = "juz") val juz: Int? = null,
    @Json(name = "page") val page: Int? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComChapterEnvelope(
    @Json(name = "verses") val verses: List<QuranComChapterVerseDto>? = null,
)

@JsonClass(generateAdapter = true)
internal data class QuranComChapterVerseDto(
    @Json(name = "id") val id: Int? = null,
    @Json(name = "verse_number") val verseNumber: Int? = null,
    @Json(name = "verse_key") val verseKey: String? = null,
    @Json(name = "text_uthmani") val textUthmani: String? = null,
    @Json(name = "juz_number") val juzNumber: Int? = null,
    @Json(name = "page_number") val pageNumber: Int? = null,
    @Json(name = "translations") val translations: List<QuranComTranslationDto>? = null,
)

/**
 * Fetches full surah ayahs (Arabic Uthmani + Bengali + English + juz/page + global ayah number).
 * Primary: Al Quran Cloud (/surah/{n}/editions/quran-uthmani,bn.bengali,en.sahih)
 * Fallback: Quran.com API v4 (/verses/by_chapter/{n}?translations=161,20&fields=text_uthmani,juz_number,page_number)
 * Arabic text is always stored verbatim from verified APIs — never AI-generated or edited.
 */
class QuranReaderApi(
    private val alQuranBaseUrl: String = AL_QURAN_BASE_URL,
    private val quranComBaseUrl: String = QURAN_COM_BASE_URL,
    private val client: OkHttpClient = SourceHttpHelper.createClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
    private val quranApiSource: QuranApiPagesDevSource = QuranApiPagesDevSource(client = client, moshi = moshi),
    private val ummahApiQuranSource: UmmahApiQuranSource = UmmahApiQuranSource(client = client, moshi = moshi),
) {
    private val surahEnvelopeAdapter = moshi.adapter(AlQuranSurahEnvelope::class.java)
    private val quranComAdapter = moshi.adapter(QuranComChapterEnvelope::class.java)

    suspend fun fetchSurah(
        surahNumber: Int,
        preferredBengaliEditionId: String = "bn.bengali",
    ): List<QuranAyahEntity> = withContext(Dispatchers.IO) {
        require(surahNumber in 1..114) { "Invalid surah number: $surahNumber" }
        val alQuranBnEdition = if (!preferredBengaliEditionId.startsWith("qc:") &&
            !preferredBengaliEditionId.startsWith("fw:") &&
            !preferredBengaliEditionId.startsWith("qapi:") &&
            !preferredBengaliEditionId.startsWith("ummah:") &&
            preferredBengaliEditionId.isNotBlank()
        ) {
            preferredBengaliEditionId
        } else {
            "bn.bengali"
        }
        val qcBnId = if (preferredBengaliEditionId.startsWith("qc:")) {
            preferredBengaliEditionId.removePrefix("qc:").toIntOrNull() ?: 161
        } else {
            161
        }

        var primaryError: Exception? = null
        // 1) Primary: Al Quran Cloud (quran-uthmani, bn.bengali, en.sahih)
        try {
            val editionsParam = "quran-uthmani,$alQuranBnEdition,en.sahih"
            val url = "${alQuranBaseUrl.trimEnd('/')}/surah/$surahNumber/editions/$editionsParam"
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 2)
            val parsed = parseAlQuranCloudSurahResponse(raw, surahNumber)
            if (parsed.isNotEmpty()) return@withContext parsed
        } catch (e: Exception) {
            primaryError = e
        }

        // 2) Secondary: Quran API (https://quranapi.pages.dev/api/{n}.json)
        try {
            val parsed = quranApiSource.fetchFullSurahAyahs(surahNumber)
            if (parsed.isNotEmpty()) return@withContext parsed
        } catch (e: Exception) {
            if (primaryError == null) primaryError = e
        }

        // 3) Tertiary: UmmahAPI Bengali (https://ummahapi.com/api/quran/surah/{n}?translation=bengali)
        try {
            val parsed = ummahApiQuranSource.fetchFullSurahAyahs(surahNumber)
            if (parsed.isNotEmpty()) return@withContext parsed
        } catch (e: Exception) {
            if (primaryError == null) primaryError = e
        }

        // Last-resort structural fallback: Quran.com API v4
        try {
            val fallbackUrl = "${quranComBaseUrl.trimEnd('/')}/verses/by_chapter/$surahNumber" +
                "?language=bn&words=false&translations=$qcBnId,20&fields=text_uthmani,juz_number,page_number&per_page=300"
            val raw = SourceHttpHelper.getStringWithRetry(client, fallbackUrl, maxAttempts = 2)
            val parsed = parseQuranComChapterResponse(raw, surahNumber, bengaliResourceId = qcBnId)
            if (parsed.isNotEmpty()) return@withContext parsed
        } catch (e: Exception) {
            throw IOException(
                "সূরা $surahNumber ডাউনলোড করা যায়নি। ইন্টারনেট সংযোগ পরীক্ষা করুন।",
                primaryError ?: e,
            )
        }

        throw IOException(
            "সূরা $surahNumber-এর আয়াত পাওয়া যায়নি।",
            primaryError,
        )
    }

    internal fun parseAlQuranCloudSurahResponse(rawJson: String, surahNumber: Int): List<QuranAyahEntity> {
        val envelope = runCatching {
            surahEnvelopeAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return emptyList()
        if (envelope.code != null && envelope.code != 200) return emptyList()
        val editions = envelope.data.orEmpty()
        if (editions.isEmpty()) return emptyList()

        val arabicEdition = editions.firstOrNull {
            it.edition?.identifier.equals("quran-uthmani", ignoreCase = true)
        } ?: editions.firstOrNull {
            it.edition?.language.equals("ar", ignoreCase = true)
        } ?: return emptyList()

        val bengaliEdition = editions.firstOrNull {
            it.edition?.identifier.equals("bn.bengali", ignoreCase = true) ||
                it.edition?.language.equals("bn", ignoreCase = true)
        }
        val englishEdition = editions.firstOrNull {
            it.edition?.identifier.equals("en.sahih", ignoreCase = true) ||
                it.edition?.language.equals("en", ignoreCase = true)
        }

        val bnByNum = bengaliEdition?.ayahs.orEmpty()
            .mapNotNull { dto -> dto.numberInSurah?.let { it to dto.text.orEmpty().trim() } }
            .toMap()
        val enByNum = englishEdition?.ayahs.orEmpty()
            .mapNotNull { dto -> dto.numberInSurah?.let { it to dto.text.orEmpty().trim() } }
            .toMap()

        return arabicEdition.ayahs.orEmpty().mapNotNull { dto ->
            val ayahNum = dto.numberInSurah ?: return@mapNotNull null
            val arabic = dto.text?.trim().orEmpty()
            if (arabic.isBlank()) return@mapNotNull null
            val globalNum = (dto.number ?: 0).coerceAtLeast(0)
            QuranAyahEntity(
                surahNumber = surahNumber,
                ayahNumber = ayahNum,
                globalNumber = globalNum,
                arabicText = arabic,
                bengaliText = bnByNum[ayahNum].orEmpty(),
                englishText = enByNum[ayahNum].orEmpty(),
                juz = (dto.juz ?: 1).coerceIn(1, 30),
                page = (dto.page ?: 1).coerceAtLeast(1),
                audioUrl = if (globalNum > 0) buildAyahAudioUrl(globalNum, ReciterOption.DEFAULT_EDITION_ID) else "",
                isBookmarked = false,
                sourceName = "Al Quran Cloud",
            )
        }.sortedBy { it.ayahNumber }
    }

    internal fun parseQuranComChapterResponse(
        rawJson: String,
        surahNumber: Int,
        bengaliResourceId: Int = 161,
    ): List<QuranAyahEntity> {
        val envelope = runCatching {
            quranComAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
        }.getOrNull() ?: return emptyList()
        return envelope.verses.orEmpty().mapNotNull { verse ->
            val ayahNum = verse.verseNumber ?: return@mapNotNull null
            val arabic = verse.textUthmani?.trim().orEmpty()
            if (arabic.isBlank()) return@mapNotNull null
            val globalNum = (verse.id ?: 0).coerceAtLeast(0)
            var bnText = ""
            var enText = ""
            verse.translations.orEmpty().forEach { tr ->
                val cleaned = stripHtmlFootnotes(tr.text.orEmpty())
                when (tr.resourceId) {
                    bengaliResourceId, 161, 162, 163 -> if (bnText.isBlank()) bnText = cleaned
                    20 -> if (enText.isBlank()) enText = cleaned
                }
            }
            QuranAyahEntity(
                surahNumber = surahNumber,
                ayahNumber = ayahNum,
                globalNumber = globalNum,
                arabicText = arabic,
                bengaliText = bnText,
                englishText = enText,
                juz = (verse.juzNumber ?: 1).coerceIn(1, 30),
                page = (verse.pageNumber ?: 1).coerceAtLeast(1),
                audioUrl = if (globalNum > 0) buildAyahAudioUrl(globalNum, ReciterOption.DEFAULT_EDITION_ID) else "",
                isBookmarked = false,
                sourceName = "Quran.com API v4",
            )
        }.sortedBy { it.ayahNumber }
    }

    companion object {
        const val AL_QURAN_BASE_URL = "https://api.alquran.cloud/v1"
        const val QURAN_COM_BASE_URL = "https://api.quran.com/api/v4"
        const val AL_QURAN_EDITIONS = "quran-uthmani,bn.bengali,en.sahih"

        private val SUP_TAG_REGEX = Regex("<sup[^>]*>.*?</sup>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        private val HTML_TAG_REGEX = Regex("<[^>]+>")

        fun buildAyahAudioUrl(globalAyahNumber: Int, reciterId: String): String {
            val safeReciter = ReciterOption.byId(reciterId).editionId
            return "https://cdn.islamic.network/quran/audio/128/$safeReciter/$globalAyahNumber.mp3"
        }

        fun stripHtmlFootnotes(raw: String): String {
            return raw
                .replace(SUP_TAG_REGEX, "")
                .replace(HTML_TAG_REGEX, "")
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replace("&#39;", "'")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}
