package com.example.audio

import android.util.Log
import com.example.data.local.prefs.BengaliCloudVoiceOption
import com.example.data.local.prefs.BengaliCloudVoiceSettings
import com.example.data.local.prefs.VoiceSettings
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Exact Bengali audio source kind actually used for the CURRENT ayah.
 * Never assumed from ayah 1 or before TTS initialization completes.
 */
enum class BengaliVoiceKind(val labelBn: String) {
    REAL("বাংলা: আসল কণ্ঠ"),
    CLOUD_TTS("বাংলা: এআই ভয়েস"),
    DEVICE_TTS("বাংলা: এআই ভয়েস"),
    NONE("বাংলা: শুধু লেখা"),
    ;

    val isAiVoice: Boolean get() = this == CLOUD_TTS || this == DEVICE_TTS
}

data class BengaliVoiceAudioResult(
    val kind: BengaliVoiceKind,
    val providerId: String,
    val voiceName: String = "",
    val file: File? = null,
    val uri: String? = null,
    val reason: String = "",
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
) {
    val hasPlayableAudio: Boolean
        get() = (file != null && file.exists() && file.length() > 0L) || !uri.isNullOrBlank()
}

data class BengaliVoiceProbeResult(
    val ok: Boolean,
    val kind: BengaliVoiceKind,
    val providerId: String,
    val voiceName: String,
    val file: File? = null,
    val uri: String? = null,
    val summaryBn: String,
    val failureDetails: List<String> = emptyList(),
)

/**
 * Pluggable Bengali voice provider interface.
 * Order enforced by [BengaliVoiceChain]:
 *  1) REAL API audio (verified via HEAD)
 *  2) CLOUD neural TTS (Azure Speech bn-BD now; Google Cloud bn-IN pluggable later)
 *  3) DEVICE TTS (only after setLanguage >= LANG_AVAILABLE AND 1s test synthesis succeeds)
 *  4) NONE (proportional text hold + one-time banner)
 */
interface BengaliVoiceProvider {
    val kind: BengaliVoiceKind
    val providerId: String
    suspend fun audioFor(surah: Int, ayah: Int, text: String, speed: Float): BengaliVoiceAudioResult?
    suspend fun checkAvailabilityReason(): String? = null
}

/**
 * Single-flight Mutex-protected map of in-flight synthesis/download tasks keyed by file name.
 * Eliminates the prefetch vs current-ayah race: concurrent callers await the SAME Deferred<File?>
 * instead of guessing with a 180 ms delay.
 */
class BengaliVoiceSingleFlight(
    private val scope: CoroutineScope,
) {
    private val mutex = Mutex()
    private val inFlight = HashMap<String, Deferred<File?>>()

    suspend fun getOrCreate(
        fileName: String,
        targetFile: File,
        produce: suspend () -> File?,
    ): File? {
        if (targetFile.exists() && targetFile.length() > 0L) {
            return targetFile
        }
        val deferred = mutex.withLock {
            if (targetFile.exists() && targetFile.length() > 0L) {
                return@withLock null
            }
            inFlight[fileName] ?: scope.async(Dispatchers.IO) {
                try {
                    produce()
                } finally {
                    mutex.withLock {
                        inFlight.remove(fileName)
                    }
                }
            }.also { created ->
                inFlight[fileName] = created
            }
        } ?: return targetFile

        return deferred.await()
    }

    suspend fun activeCount(): Int = mutex.withLock { inFlight.size }
}

/**
 * Disk cache path and key helpers keyed by (surah, ayah, provider, voice, speed).
 */
object BengaliVoiceCache {
    const val CACHE_DIR_NAME = "quran_bn_voice"

    fun dirFor(cacheDir: File): File = File(cacheDir, CACHE_DIR_NAME).apply {
        if (!exists()) mkdirs()
    }

    fun buildFileName(
        surahNumber: Int,
        ayahNumber: Int,
        providerId: String,
        voiceName: String,
        speed: Float,
        extension: String,
    ): String {
        val safeProvider = providerId.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")
        val safeVoice = voiceName.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9_-]"), "_")
        val speedTag = "%.1f".format(Locale.US, VoiceSettings.sanitizeBengaliSpeed(speed)).replace('.', 'p')
        val ext = extension.trimStart('.').lowercase(Locale.ROOT).ifBlank { "mp3" }
        return "bn_s${surahNumber}_a${ayahNumber}_${safeProvider}_${safeVoice}_$speedTag.$ext"
    }

    fun currentMonthKey(epochMs: Long = System.currentTimeMillis()): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Date(epochMs))

    fun computeTextHoldDurationMs(text: String): Long =
        (text.trim().length * 60L).coerceIn(2_000L, 12_000L)
}

/**
 * Provider 1: REAL Bengali audio URLs discovered from alquran.cloud / quran.com.
 * Always verifies each URL with a HEAD request before choosing it.
 */
class RealApiBengaliVoiceProvider(
    private val lookupUrl: suspend (surah: Int, ayah: Int) -> String?,
    private val verifyHead: suspend (url: String) -> Boolean,
) : BengaliVoiceProvider {
    override val kind: BengaliVoiceKind = BengaliVoiceKind.REAL
    override val providerId: String = "real_api"

    @Volatile
    private var lastFailureReason: String = "কোনো যাচাইকৃত বাংলা অডিও সংস্করণ পাওয়া যায়নি"

    override suspend fun checkAvailabilityReason(): String? = lastFailureReason

    override suspend fun audioFor(surah: Int, ayah: Int, text: String, speed: Float): BengaliVoiceAudioResult? {
        val raw = runCatching { lookupUrl(surah, ayah) }.getOrNull()
        val normalized = raw?.takeIf { it.isNotBlank() }?.let { DuaAudioResolver.normalizeAudioUrl(it) }
        if (normalized == null) {
            lastFailureReason = "কোনো আসল বাংলা অডিও URL পাওয়া যায়নি"
            return null
        }
        val reachable = runCatching { verifyHead(normalized) }.getOrDefault(false)
        if (!reachable) {
            lastFailureReason = "আসল বাংলা অডিও URL HEAD যাচাইয়ে ব্যর্থ ($normalized)"
            logDebug("RealApi HEAD failed for surah=$surah ayah=$ayah url=$normalized")
            return null
        }
        lastFailureReason = ""
        return BengaliVoiceAudioResult(
            kind = BengaliVoiceKind.REAL,
            providerId = providerId,
            voiceName = "api",
            uri = normalized,
            reason = "HEAD যাচাইকৃত আসল বাংলা অডিও",
        )
    }
}

@JsonClass(generateAdapter = true)
internal data class AzureVoiceListItem(
    @Json(name = "ShortName") val shortName: String? = null,
    @Json(name = "DisplayName") val displayName: String? = null,
    @Json(name = "LocalName") val localName: String? = null,
    @Json(name = "Gender") val gender: String? = null,
    @Json(name = "Locale") val locale: String? = null,
    @Json(name = "VoiceType") val voiceType: String? = null,
)

/**
 * Provider 2: Azure Speech REST Neural TTS (bn-BD: Nabanita / Pradeep).
 * - Sends ONLY the ayah text inside SSML.
 * - 12 s timeout, retries once on transient error/5xx.
 * - Caches MP3 files forever on disk keyed by (surah, ayah, provider, voice, speed).
 * - Tracks monthly character usage against the 500,000-char free tier limit.
 * - Behind [BengaliVoiceProvider] so Google Cloud TTS (bn-IN) can be added cleanly later.
 */
class AzureCloudBengaliVoiceProvider(
    private val cacheDirProvider: () -> File,
    private val settingsProvider: suspend () -> BengaliCloudVoiceSettings,
    private val keyDecryptor: (BengaliCloudVoiceSettings) -> String,
    private val onCharsUsed: suspend (chars: Long, monthKey: String) -> Unit,
    private val singleFlight: BengaliVoiceSingleFlight,
    private val httpClient: OkHttpClient = defaultCloudClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) : BengaliVoiceProvider {

    override val kind: BengaliVoiceKind = BengaliVoiceKind.CLOUD_TTS
    override val providerId: String = "azure_bn"

    private val voiceListAdapter = moshi.adapter<List<AzureVoiceListItem>>(
        Types.newParameterizedType(List::class.java, AzureVoiceListItem::class.java),
    )

    @Volatile
    private var lastFailureReason: String = "ক্লাউড ভয়েস কী দেওয়া হয়নি"

    override suspend fun checkAvailabilityReason(): String? {
        val cfg = settingsProvider()
        val key = keyDecryptor(cfg)
        val region = BengaliCloudVoiceSettings.sanitizeRegion(cfg.region)
        return when {
            key.isBlank() -> "ক্লাউড ভয়েস (Azure) কী দেওয়া হয়নি"
            region.isBlank() -> "ক্লাউড ভয়েস রিজিয়ন সঠিক নয়"
            else -> null
        }
    }

    fun getLastFailureReason(): String = lastFailureReason

    /**
     * Queries GET https://{region}.tts.speech.microsoft.com/cognitiveservices/voices/list
     * to verify current bn-BD neural voice names.
     */
    suspend fun fetchAvailableBnBdVoices(): Result<List<BengaliCloudVoiceOption>> = withContext(Dispatchers.IO) {
        val cfg = settingsProvider()
        val key = keyDecryptor(cfg)
        val region = BengaliCloudVoiceSettings.sanitizeRegion(cfg.region)
        if (key.isBlank() || region.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Azure কী ও রিজিয়ন দিন"))
        }
        val url = "https://$region.tts.speech.microsoft.com/cognitiveservices/voices/list"
        val request = Request.Builder()
            .url(url)
            .get()
            .addHeader("Ocp-Apim-Subscription-Key", key)
            .addHeader("User-Agent", "AdaptiveDua")
            .build()
        runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("HTTP ${resp.code}: ভয়েস তালিকা পাওয়া যায়নি")
                }
                val body = resp.body?.string().orEmpty()
                val parsed = voiceListAdapter.fromJson(body).orEmpty()
                parsed.filter {
                    it.locale?.startsWith("bn-", ignoreCase = true) == true && !it.shortName.isNullOrBlank()
                }.map { item ->
                    val short = item.shortName!!.trim()
                    val label = when {
                        short.contains("Nabanita", ignoreCase = true) -> "নবনিতা (নারী • BD)"
                        short.contains("Pradeep", ignoreCase = true) -> "প্রদ্বীপ (পুরুষ • BD)"
                        short.contains("Tanishaa", ignoreCase = true) -> "তানিশা (নারী • IN)"
                        short.contains("Bashkar", ignoreCase = true) -> "ভাস্কর (পুরুষ • IN)"
                        else -> "${item.localName?.takeIf { it.isNotBlank() } ?: item.displayName ?: short} (${item.locale.orEmpty()})"
                    }
                    BengaliCloudVoiceOption(
                        shortName = short,
                        labelBn = label,
                        gender = item.gender.orEmpty(),
                    )
                }.ifEmpty { BengaliCloudVoiceOption.VERIFIED_BN_BD_VOICES }
            }
        }
    }

    override suspend fun audioFor(surah: Int, ayah: Int, text: String, speed: Float): BengaliVoiceAudioResult? {
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            lastFailureReason = "বাংলা অনুবাদ টেক্সট খালি"
            return null
        }
        val cfg = settingsProvider()
        val key = keyDecryptor(cfg)
        val region = BengaliCloudVoiceSettings.sanitizeRegion(cfg.region)
        if (key.isBlank()) {
            lastFailureReason = "ক্লাউড ভয়েস কী দেওয়া হয়নি"
            return null
        }
        if (region.isBlank()) {
            lastFailureReason = "ক্লাউড ভয়েস রিজিয়ন সঠিক নয়"
            return null
        }
        val voice = cfg.voiceName.ifBlank { BengaliCloudVoiceOption.DEFAULT_VOICE }
        val fileName = BengaliVoiceCache.buildFileName(
            surahNumber = surah,
            ayahNumber = ayah,
            providerId = providerId,
            voiceName = voice,
            speed = speed,
            extension = "mp3",
        )
        val outFile = File(BengaliVoiceCache.dirFor(cacheDirProvider()), fileName)
        val alreadyCached = outFile.exists() && outFile.length() > 0L

        val resultFile = singleFlight.getOrCreate(fileName, outFile) {
            synthesizeWithRetry(
                key = key,
                region = region,
                voiceName = voice,
                text = cleanText,
                speed = speed,
                outFile = outFile,
            )
        }
        return if (resultFile != null && resultFile.exists() && resultFile.length() > 0L) {
            lastFailureReason = ""
            BengaliVoiceAudioResult(
                kind = BengaliVoiceKind.CLOUD_TTS,
                providerId = providerId,
                voiceName = voice,
                file = resultFile,
                reason = if (alreadyCached) "ক্যাশড ক্লাউড MP3" else "নতুন ক্লাউড MP3 ($region)",
                sizeBytes = resultFile.length(),
            )
        } else {
            null
        }
    }

    private suspend fun synthesizeWithRetry(
        key: String,
        region: String,
        voiceName: String,
        text: String,
        speed: Float,
        outFile: File,
    ): File? = withContext(Dispatchers.IO) {
        val url = "https://$region.tts.speech.microsoft.com/cognitiveservices/v1"
        val ssml = buildSsml(voiceName = voiceName, text = text, speed = speed)
        val mediaType = "application/ssml+xml".toMediaType()
        var lastError = "ক্লাউড অডিও তৈরি ব্যর্থ"

        for (attempt in 1..2) {
            val request = Request.Builder()
                .url(url)
                .post(ssml.toRequestBody(mediaType))
                .addHeader("Ocp-Apim-Subscription-Key", key)
                .addHeader("Content-Type", "application/ssml+xml")
                .addHeader("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
                .addHeader("User-Agent", "AdaptiveDua")
                .build()
            try {
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            val tmp = File(outFile.parentFile, "${outFile.name}.tmp")
                            tmp.writeBytes(bytes)
                            if (outFile.exists()) outFile.delete()
                            if (!tmp.renameTo(outFile)) {
                                tmp.copyTo(outFile, overwrite = true)
                                tmp.delete()
                            }
                            onCharsUsed(text.length.toLong(), BengaliVoiceCache.currentMonthKey())
                            return@withContext outFile
                        }
                        lastError = "ক্লাউড থেকে খালি অডিও এসেছে"
                    } else {
                        lastError = when (response.code) {
                            401, 403 -> "Azure কী বা রিজিয়ন অবৈধ (HTTP ${response.code})"
                            429 -> "Azure রেট/কোটা সীমা অতিক্রম (HTTP 429)"
                            else -> "Azure ত্রুটি (HTTP ${response.code})"
                        }
                        if (response.code in 400..499 && response.code != 429) {
                            lastFailureReason = lastError
                            return@withContext null
                        }
                    }
                }
            } catch (_: UnknownHostException) {
                lastError = "ইন্টারনেট সংযোগ নেই"
            } catch (e: IOException) {
                lastError = "নেটওয়ার্ক ত্রুটি: ${e.message ?: "টাইমআউট"}"
            } catch (e: Exception) {
                lastError = "ক্লাউড ত্রুটি: ${e.message ?: "অজানা"}"
                lastFailureReason = lastError
                return@withContext null
            }
        }
        lastFailureReason = lastError
        null
    }

    companion object {
        fun voiceLocaleFor(voiceName: String): String {
            val clean = voiceName.trim()
            return when {
                clean.startsWith("bn-IN", ignoreCase = true) -> "bn-IN"
                clean.startsWith("bn-BD", ignoreCase = true) -> "bn-BD"
                else -> "bn-BD"
            }
        }

        fun buildSsml(voiceName: String, text: String, speed: Float): String {
            val safeSpeed = VoiceSettings.sanitizeBengaliSpeed(speed)
            val ratePercent = when {
                safeSpeed <= 0.85f -> "-20%"
                safeSpeed >= 1.15f -> "+20%"
                else -> "0%"
            }
            val escapedText = escapeXml(text)
            val safeVoice = escapeXml(voiceName.ifBlank { BengaliCloudVoiceOption.DEFAULT_VOICE })
            val locale = voiceLocaleFor(safeVoice)
            return "<speak version='1.0' xml:lang='$locale'>" +
                "<voice xml:lang='$locale' name='$safeVoice'>" +
                "<prosody rate='$ratePercent'>$escapedText</prosody>" +
                "</voice></speak>"
        }

        fun escapeXml(raw: String): String = buildString(raw.length + 16) {
            raw.forEach { ch ->
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> append(ch)
                }
            }
        }

        fun defaultCloudClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }
}

/**
 * Result of checking & test-synthesizing device TextToSpeech once after initialization.
 */
data class DeviceTtsProbeSnapshot(
    val available: Boolean,
    val localeTag: String = "",
    val engineName: String = "",
    val reasonBn: String = "ফোনের TTS এখনও প্রস্তুত হয়নি",
)

/**
 * Pure testable adapter over Android TextToSpeech so unit tests can verify:
 *  - setLanguage() return code (>= LANG_AVAILABLE) is checked
 *  - 1-second test synthesis is run once and cached
 *  - concurrent synthesis for the same file awaits the SAME Deferred (no 180 ms race)
 */
interface DeviceTtsEngineAdapter {
    val isReady: Boolean
    val engineName: String
    fun setLanguageCode(languageTag: String): Int
    suspend fun synthesizeToFile(text: String, languageTag: String, speed: Float, outFile: File): Boolean
}

class DeviceTtsBengaliVoiceProvider(
    private val cacheDirProvider: () -> File,
    private val adapterProvider: () -> DeviceTtsEngineAdapter?,
    private val singleFlight: BengaliVoiceSingleFlight,
) : BengaliVoiceProvider {

    override val kind: BengaliVoiceKind = BengaliVoiceKind.DEVICE_TTS
    override val providerId: String = "device_tts"

    private val probeMutex = Mutex()

    @Volatile
    private var cachedProbe: DeviceTtsProbeSnapshot? = null

    fun resetProbeCache() {
        cachedProbe = null
    }

    fun getCachedProbe(): DeviceTtsProbeSnapshot? = cachedProbe

    /**
     * Checks setLanguage(bn-BD or bn-IN) >= LANG_AVAILABLE AND verifies a 1-second test synthesis.
     * Cached after the first completed probe when the TTS engine is ready.
     */
    suspend fun ensureProbed(): DeviceTtsProbeSnapshot {
        val adapter = adapterProvider()
            ?: return DeviceTtsProbeSnapshot(false, reasonBn = "ফোনের TTS ইঞ্জিন নেই")
        if (!adapter.isReady) {
            return DeviceTtsProbeSnapshot(false, reasonBn = "ফোনের TTS এখনও চালু হচ্ছে")
        }
        cachedProbe?.let { return it }

        return probeMutex.withLock {
            cachedProbe?.let { return@withLock it }
            val result = runProbe(adapter)
            cachedProbe = result
            result
        }
    }

    private suspend fun runProbe(adapter: DeviceTtsEngineAdapter): DeviceTtsProbeSnapshot {
        val candidateLocales = listOf("bn-BD", "bn-IN")
        var selectedLocale: String? = null
        var lastCode = -99

        for (tag in candidateLocales) {
            val code = runCatching { adapter.setLanguageCode(tag) }.getOrDefault(-2)
            lastCode = code
            if (code >= 0) { // TextToSpeech.LANG_AVAILABLE == 0, COUNTRY_AVAILABLE == 1, COUNTRY_VAR_AVAILABLE == 2
                selectedLocale = tag
                break
            }
        }

        if (selectedLocale == null) {
            val reason = when (lastCode) {
                -1 -> "ফোনে বাংলা টিটিএস ডেটা ইনস্টল করা নেই (LANG_MISSING_DATA)"
                -2 -> "ফোনের টিটিএস ইঞ্জিন বাংলা সমর্থন করে না (LANG_NOT_SUPPORTED)"
                else -> "ফোনে বাংলা টিটিএস ভাষা পাওয়া যায়নি (code=$lastCode)"
            }
            return DeviceTtsProbeSnapshot(
                available = false,
                engineName = adapter.engineName,
                reasonBn = reason,
            )
        }

        val testFile = File(BengaliVoiceCache.dirFor(cacheDirProvider()), "bn_tts_probe_test.wav")
        if (testFile.exists()) testFile.delete()
        val synthOk = runCatching {
            adapter.synthesizeToFile(
                text = "বিসমিল্লাহ",
                languageTag = selectedLocale,
                speed = 1.0f,
                outFile = testFile,
            )
        }.getOrDefault(false) && testFile.exists() && testFile.length() > 0L

        runCatching { testFile.delete() }
        return if (synthOk) {
            DeviceTtsProbeSnapshot(
                available = true,
                localeTag = selectedLocale,
                engineName = adapter.engineName,
                reasonBn = "যাচাইকৃত ফোন TTS ($selectedLocale)",
            )
        } else {
            DeviceTtsProbeSnapshot(
                available = false,
                localeTag = selectedLocale,
                engineName = adapter.engineName,
                reasonBn = "বাংলা TTS ভাষা থাকলেও অডিও তৈরি হয়নি ($selectedLocale)",
            )
        }
    }

    override suspend fun checkAvailabilityReason(): String? {
        val probe = ensureProbed()
        return if (probe.available) null else probe.reasonBn
    }

    override suspend fun audioFor(surah: Int, ayah: Int, text: String, speed: Float): BengaliVoiceAudioResult? {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return null
        val adapter = adapterProvider() ?: return null
        if (!adapter.isReady) return null
        val probe = ensureProbed()
        if (!probe.available) return null

        val voiceKey = "${probe.localeTag}_${probe.engineName}"
        val fileName = BengaliVoiceCache.buildFileName(
            surahNumber = surah,
            ayahNumber = ayah,
            providerId = providerId,
            voiceName = voiceKey,
            speed = speed,
            extension = "wav",
        )
        val outFile = File(BengaliVoiceCache.dirFor(cacheDirProvider()), fileName)
        val alreadyCached = outFile.exists() && outFile.length() > 0L

        val resultFile = singleFlight.getOrCreate(fileName, outFile) {
            val ok = runCatching {
                adapter.synthesizeToFile(
                    text = cleanText,
                    languageTag = probe.localeTag,
                    speed = VoiceSettings.sanitizeBengaliSpeed(speed),
                    outFile = outFile,
                )
            }.getOrDefault(false)
            if (ok && outFile.exists() && outFile.length() > 0L) outFile else null
        }

        return if (resultFile != null && resultFile.exists() && resultFile.length() > 0L) {
            BengaliVoiceAudioResult(
                kind = BengaliVoiceKind.DEVICE_TTS,
                providerId = providerId,
                voiceName = probe.localeTag,
                file = resultFile,
                reason = if (alreadyCached) "ক্যাশড ফোন TTS WAV" else "নতুন ফোন TTS (${probe.localeTag})",
                sizeBytes = resultFile.length(),
            )
        } else {
            null
        }
    }
}

/**
 * Coordinates the strict per-ayah provider chain:
 *   1) REAL API audio (HEAD verified)
 *   2) CLOUD neural TTS (Azure Speech bn-BD)
 *   3) DEVICE TTS (probed & verified)
 *   4) NONE (returns reason + triggers proportional text hold & one-time banner)
 */
class BengaliVoiceChain(
    private val providers: List<BengaliVoiceProvider>,
    private val aiVoiceEnabledProvider: suspend () -> Boolean = { true },
) {
    suspend fun resolveForAyah(
        surah: Int,
        ayah: Int,
        text: String,
        speed: Float,
    ): BengaliVoiceAudioResult {
        val aiAllowed = runCatching { aiVoiceEnabledProvider() }.getOrDefault(false)
        val reasons = mutableListOf<String>()
        for (provider in providers) {
            if (provider.kind.isAiVoice && !aiAllowed) {
                reasons.add("${provider.providerId}: এআই ভয়েস (শেষ উপায়) বন্ধ আছে")
                continue
            }
            val res = runCatching {
                provider.audioFor(surah = surah, ayah = ayah, text = text, speed = speed)
            }.getOrNull()
            if (res != null && res.hasPlayableAudio) {
                logDebug(
                    "surah=$surah ayah=$ayah chosen=${res.providerId} kind=${res.kind} " +
                        "voice=${res.voiceName} size=${res.sizeBytes}B reason=${res.reason}",
                )
                return res
            }
            val failReason = runCatching { provider.checkAvailabilityReason() }.getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: "উপলব্ধ নয়"
            reasons.add("${provider.providerId}: $failReason")
        }
        val combined = reasons.joinToString(" | ")
        logDebug("surah=$surah ayah=$ayah chosen=NONE reasons=[$combined]")
        return BengaliVoiceAudioResult(
            kind = BengaliVoiceKind.NONE,
            providerId = "none",
            reason = combined,
        )
    }

    suspend fun probeChain(sampleText: String = TEST_SAMPLE_BN, speed: Float = 1.0f): BengaliVoiceProbeResult {
        val aiAllowed = runCatching { aiVoiceEnabledProvider() }.getOrDefault(false)
        val details = mutableListOf<String>()
        for (provider in providers) {
            if (provider.kind.isAiVoice && !aiAllowed) {
                details.add("${provider.providerId}: এআই ভয়েস (শেষ উপায়) বন্ধ আছে")
                continue
            }
            val res = runCatching {
                provider.audioFor(surah = 0, ayah = 0, text = sampleText, speed = speed)
            }.getOrNull()
            if (res != null && res.hasPlayableAudio) {
                return BengaliVoiceProbeResult(
                    ok = true,
                    kind = res.kind,
                    providerId = res.providerId,
                    voiceName = res.voiceName,
                    file = res.file,
                    uri = res.uri,
                    summaryBn = "ব্যবহৃত হয়েছে: ${res.kind.labelBn} (${res.voiceName.ifBlank { res.providerId }})",
                    failureDetails = details,
                )
            }
            val r = (provider as? AzureCloudBengaliVoiceProvider)?.getLastFailureReason()
                ?.takeIf { it.isNotBlank() }
                ?: runCatching { provider.checkAvailabilityReason() }.getOrNull()
                ?: "অনুপলব্ধ"
            details.add("${provider.providerId}: $r")
        }
        return BengaliVoiceProbeResult(
            ok = false,
            kind = BengaliVoiceKind.NONE,
            providerId = "none",
            voiceName = "",
            summaryBn = "বাংলা: শুধু লেখা (কোনো বাংলা কণ্ঠ পাওয়া যায়নি)",
            failureDetails = details,
        )
    }

    companion object {
        const val TEST_SAMPLE_BN = "বিসমিল্লাহির রাহমানির রাহিম অর্থ: পরম করুণাময় ও অতি দয়ালু আল্লাহর নামে"
    }
}

private fun logDebug(msg: String) {
    runCatching { Log.d("BengaliVoice", msg) }
}
