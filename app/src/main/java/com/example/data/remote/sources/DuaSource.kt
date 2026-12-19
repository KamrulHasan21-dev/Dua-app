package com.example.data.remote.sources

import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Normalized DTO emitted by every independent DuaSource implementation.
 */
data class DuaDto(
    val stableKey: String,
    val quranRef: String = "",
    val titleBn: String = "",
    val titleEn: String = "",
    val arabicText: String = "",
    val bengaliPronunciation: String = "",
    val transliteration: String = "",
    val bengaliMeaning: String = "",
    val englishTranslation: String = "",
    val sourceReference: String = "",
    val category: String = "General",
    val contextTags: String = "",
    val audioUrl: String = "",
    val audioSource: String = "",
    val sourceName: String,
    val sourceType: String,
    val remoteId: String = "",
    val isArabicFromVerifiedApi: Boolean = false,
)

/**
 * Common contract for all free Islamic data sources.
 * Each source is independent, failure-tolerant, and must never crash sync when unreachable.
 */
interface DuaSource {
    val sourceKey: String
    val sourceDisplayName: String
    suspend fun fetch(): List<DuaDto>
}

data class QuranDuaRefItem(
    val ref: String,
    val titleBn: String = "",
    val titleEn: String = "",
    val category: String = "Quranic Duas",
    val tags: String = "quranic",
)

/**
 * Shared OkHttp client builder (15s timeouts) and bounded retry with exponential backoff.
 */
object SourceHttpHelper {
    const val TIMEOUT_SECONDS = 15L

    fun createClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    suspend fun getStringWithRetry(
        client: OkHttpClient,
        url: String,
        maxAttempts: Int = 2,
        initialBackoffMs: Long = 350L,
    ): String {
        var attempt = 0
        var backoff = initialBackoffMs
        var lastError: Exception? = null

        while (attempt < maxAttempts) {
            attempt++
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "application/json")
                    .header("User-Agent", "AdaptiveDuaAndroid/1.7")
                    .build()
                client.newCall(request).execute().use { response ->
                    val code = response.code
                    if (response.isSuccessful) {
                        val raw = response.body?.string().orEmpty()
                        // Strip UTF-8 BOM if present (common on Hisn al-Muslim static JSON)
                        return raw.removePrefix("\uFEFF")
                    }
                    if (code == 429 || code in 500..599) {
                        lastError = IOException("HTTP $code from $url")
                    } else {
                        throw IOException("HTTP $code from $url")
                    }
                }
            } catch (e: IOException) {
                lastError = e
                if (attempt >= maxAttempts) throw e
            }
            if (attempt < maxAttempts) {
                delay(backoff)
                backoff *= 2
            }
        }
        throw lastError ?: IOException("Failed to fetch $url")
    }
}
