package com.example.data.remote.sources

import com.example.audio.BengaliVoiceAudioResult
import com.example.audio.BengaliVoiceKind
import com.example.audio.BengaliVoiceProvider
import com.example.audio.DuaAudioResolver
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Schema for optional user-configured `{base}/manifest.json`:
 * {
 *   "version": 1,
 *   "voice": "<name>",
 *   "translator": "<name>",
 *   "pattern": "{base}/bn/{surah3}_{ayah3}.mp3",
 *   "surahs": {"1": 7, "2": 286, ...}
 * }
 */
@JsonClass(generateAdapter = true)
data class HostedBengaliManifest(
    @Json(name = "version") val version: Int? = null,
    @Json(name = "voice") val voice: String? = null,
    @Json(name = "translator") val translator: String? = null,
    @Json(name = "pattern") val pattern: String? = null,
    @Json(name = "surahs") val surahs: Map<String, Int>? = null,
) {
    val isValid: Boolean
        get() = version == 1 &&
            !pattern.isNullOrBlank() &&
            !surahs.isNullOrEmpty()

    val surahCount: Int get() = surahs?.size ?: 0

    fun hasAyah(surah: Int, ayah: Int): Boolean {
        if (!isValid || surah !in 1..114 || ayah < 1) return false
        val maxAyah = surahs?.get(surah.toString()) ?: return false
        return ayah <= maxAyah
    }

    fun resolveAyahUrl(baseUrl: String, surah: Int, ayah: Int): String? {
        if (!hasAyah(surah, ayah)) return null
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (cleanBase.isBlank()) return null
        val surah3 = String.format(Locale.US, "%03d", surah)
        val ayah3 = String.format(Locale.US, "%03d", ayah)
        val raw = pattern!!.trim()
            .replace("{base}", cleanBase)
            .replace("{surah3}", surah3)
            .replace("{ayah3}", ayah3)
            .replace("{surah}", surah.toString())
            .replace("{ayah}", ayah.toString())
        return DuaAudioResolver.normalizeAudioUrl(raw)
    }

    fun attributionLabelBn(): String {
        val v = voice?.trim().orEmpty()
        val t = translator?.trim().orEmpty()
        return when {
            v.isNotBlank() && t.isNotBlank() -> "$t • কণ্ঠ: $v"
            v.isNotBlank() -> "কণ্ঠ: $v"
            t.isNotBlank() -> t
            else -> "হোস্টেড বাংলা অডিও"
        }
    }
}

data class HostedBengaliTestResult(
    val ok: Boolean,
    val messageBn: String,
    val manifest: HostedBengaliManifest? = null,
)

/**
 * Optional human-voiced Bengali meaning server configured by the user in Settings.
 * - Base URL is empty by default (NO third-party dataset URL is ever hard-coded).
 * - Fetches `{base}/manifest.json`, resolves per-ayah URLs, verifies with HTTP HEAD (cached),
 *   and returns BengaliVoiceKind.REAL with voice/translator names from the manifest.
 * - If base URL is empty or unreachable, cleanly returns null and is skipped.
 */
class HostedBengaliAudioProvider(
    private val baseUrlProvider: suspend () -> String,
    private val client: OkHttpClient = SourceHttpHelper.sharedClient(),
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
    private val verifyHead: (suspend (String) -> Boolean)? = null,
) : BengaliVoiceProvider {

    override val kind: BengaliVoiceKind = BengaliVoiceKind.REAL
    override val providerId: String = "hosted_bn_audio"

    private val manifestAdapter = moshi.adapter(HostedBengaliManifest::class.java)
    private val manifestCache = ConcurrentHashMap<String, HostedBengaliManifest>()
    private val headCache = ConcurrentHashMap<String, Boolean>()

    @Volatile
    private var lastManifestForPlayback: HostedBengaliManifest? = null

    @Volatile
    private var lastFailureReason: String = "বাংলা অডিও সার্ভার সেট করা হয়নি"

    private val headClient: OkHttpClient by lazy {
        client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .callTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    fun clearCache() {
        manifestCache.clear()
        headCache.clear()
        lastManifestForPlayback = null
    }

    fun getLastLoadedManifest(): HostedBengaliManifest? = lastManifestForPlayback

    override suspend fun checkAvailabilityReason(): String? {
        val base = normalizeBaseUrl(baseUrlProvider())
        if (base.isBlank()) return "বাংলা অডিও সার্ভার সেট করা হয়নি"
        val manifest = manifestCache[base]
        return if (manifest != null && manifest.isValid) null else lastFailureReason
    }

    suspend fun testServer(rawBaseUrl: String): HostedBengaliTestResult = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(rawBaseUrl)
        if (base.isBlank()) {
            return@withContext HostedBengaliTestResult(
                ok = false,
                messageBn = "সঠিক HTTP/HTTPS সার্ভার URL দিন",
            )
        }
        if (isQuranJsonCatalogHost(base)) {
            lastFailureReason = QURAN_JSON_HELP_BN
            return@withContext HostedBengaliTestResult(
                ok = false,
                messageBn = QURAN_JSON_HELP_BN,
            )
        }
        manifestCache.remove(base)
        val manifest = fetchManifest(base)
            ?: return@withContext HostedBengaliTestResult(
                ok = false,
                messageBn = lastFailureReason,
            )

        // Probe first available ayah from manifest via HEAD
        val sampleSurah = manifest.surahs?.keys?.mapNotNull { it.toIntOrNull() }?.sorted()?.firstOrNull()
        val sampleUrl = sampleSurah?.let { manifest.resolveAyahUrl(base, it, 1) }
        val headOk = if (sampleUrl != null) verifyReachable(sampleUrl) else false

        if (!headOk) {
            return@withContext HostedBengaliTestResult(
                ok = false,
                manifest = manifest,
                messageBn = "Manifest পাওয়া গেছে (${manifest.surahCount}টি সূরা), কিন্তু নমুনা অডিও ($sampleUrl) পাওয়া যায়নি",
            )
        }
        HostedBengaliTestResult(
            ok = true,
            manifest = manifest,
            messageBn = "সংযুক্ত হয়েছে: ${manifest.attributionLabelBn()} (${manifest.surahCount}টি সূরা)",
        )
    }

    override suspend fun audioFor(
        surah: Int,
        ayah: Int,
        text: String,
        speed: Float,
    ): BengaliVoiceAudioResult? = withContext(Dispatchers.IO) {
        val base = normalizeBaseUrl(baseUrlProvider())
        if (base.isBlank()) {
            lastFailureReason = "বাংলা অডিও সার্ভার সেট করা হয়নি"
            return@withContext null
        }
        if (surah !in 1..114 || ayah < 1) return@withContext null

        val manifest = manifestCache[base] ?: fetchManifest(base) ?: return@withContext null
        lastManifestForPlayback = manifest

        val resolvedUrl = manifest.resolveAyahUrl(base, surah, ayah) ?: run {
            lastFailureReason = "Manifest-এ সূরা $surah আয়াত $ayah নেই"
            return@withContext null
        }

        val reachable = verifyReachable(resolvedUrl)
        if (!reachable) {
            lastFailureReason = "হোস্টেড অডিও HEAD যাচাই ব্যর্থ ($resolvedUrl)"
            return@withContext null
        }

        lastFailureReason = ""
        BengaliVoiceAudioResult(
            kind = BengaliVoiceKind.REAL,
            providerId = providerId,
            voiceName = manifest.attributionLabelBn(),
            uri = resolvedUrl,
            reason = "Manifest + HEAD যাচাইকৃত (${manifest.voice.orEmpty()})",
        )
    }

    private suspend fun fetchManifest(cleanBase: String): HostedBengaliManifest? {
        if (isQuranJsonCatalogHost(cleanBase)) {
            lastFailureReason = QURAN_JSON_HELP_BN
            return null
        }
        val url = "$cleanBase/manifest.json"
        return try {
            val raw = SourceHttpHelper.getStringWithRetry(client, url, maxAttempts = 1)
            val trimmed = raw.removePrefix("\uFEFF").trimStart()
            if (trimmed.isEmpty() || !trimmed.startsWith("{")) {
                lastFailureReason = if (looksLikeQuranJsonApi(cleanBase)) {
                    QURAN_JSON_HELP_BN
                } else {
                    "এই সার্ভারে বৈধ manifest.json পাওয়া যায়নি (শুধু নিজস্ব বাংলা অডিও সার্ভারের জন্য)"
                }
                return null
            }
            val parsed = parseManifest(raw)
            if (parsed == null || !parsed.isValid) {
                lastFailureReason = "manifest.json অবৈধ (version=1, pattern এবং surahs প্রয়োজন)"
                null
            } else {
                manifestCache[cleanBase] = parsed
                lastManifestForPlayback = parsed
                parsed
            }
        } catch (e: Exception) {
            lastFailureReason = if (looksLikeQuranJsonApi(cleanBase)) {
                QURAN_JSON_HELP_BN
            } else {
                "সার্ভার পাওয়া যায়নি ($url): ${e.message ?: "নেটওয়ার্ক ত্রুটি"}"
            }
            null
        }
    }

    private suspend fun looksLikeQuranJsonApi(cleanBase: String): Boolean {
        return runCatching {
            val raw = SourceHttpHelper.getStringWithRetry(
                client = client,
                url = "$cleanBase/translations/index.json",
                maxAttempts = 1,
            )
            raw.contains("bn-zakaria") || raw.contains("bn-rwwad")
        }.getOrDefault(false)
    }

    private suspend fun verifyReachable(url: String): Boolean {
        headCache[url]?.let { return it }
        val customVerify = verifyHead
        val ok = if (customVerify != null) {
            runCatching { customVerify(url) }.getOrDefault(false)
        } else {
            runCatching {
                val req = Request.Builder().url(url).head().build()
                headClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use false
                    val ct = resp.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                    ct.isBlank() ||
                        ct.startsWith("audio/") ||
                        ct.contains("octet-stream") ||
                        ct.contains("mpeg")
                }
            }.getOrDefault(false)
        }
        headCache[url] = ok
        return ok
    }

    internal fun parseManifest(rawJson: String): HostedBengaliManifest? = runCatching {
        manifestAdapter.fromJson(rawJson.removePrefix("\uFEFF"))
    }.getOrNull()

    companion object {
        const val QURAN_JSON_HOST = "quran-json.risanb.com"
        const val QURAN_JSON_HELP_BN =
            "quran-json.risanb.com বাংলা টেক্সট অনুবাদ ও আরবি তিলাওয়াতের API — এতে বাংলা অডিও MP3 ফাইল নেই। " +
                "টেক্সটের জন্য ‘বাংলা অনুবাদক’ থেকে quran-json বেছে নিন এবং কণ্ঠের জন্য নিচের বাংলা ভয়েস মডেল ব্যবহার করুন।"

        fun isQuranJsonCatalogHost(rawUrl: String): Boolean {
            val normalized = normalizeBaseUrl(rawUrl)
            if (normalized.isBlank()) return false
            val withoutScheme = normalized.substringAfter("://", "")
            val host = withoutScheme.substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
            return host == QURAN_JSON_HOST || host.endsWith(".$QURAN_JSON_HOST")
        }

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            if (trimmed.isBlank()) return ""
            return if (trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true)
            ) {
                trimmed
            } else {
                ""
            }
        }
    }
}
