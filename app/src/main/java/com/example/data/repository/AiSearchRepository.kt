package com.example.data.repository

import com.example.data.local.db.AiSearchCacheDao
import com.example.data.local.db.AiSearchCacheEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.AIProvider
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiSearchMatch
import com.example.data.remote.AiSearchResponse
import com.example.domain.recommendation.AiCatalogIndexBuilder
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AiRecommendedDuaItem(
    val dua: DuaEntity,
    val reason: String,
)

sealed class AiSearchOutcome {
    data class Success(
        val items: List<AiRecommendedDuaItem>,
        val fromCache: Boolean,
    ) : AiSearchOutcome()

    data class Error(val message: String) : AiSearchOutcome()
}

@JsonClass(generateAdapter = true)
internal data class CachedAiSearchEnvelope(
    @Json(name = "results") val results: List<CachedAiSearchItem>,
)

@JsonClass(generateAdapter = true)
internal data class CachedAiSearchItem(
    @Json(name = "id") val id: String,
    @Json(name = "reason") val reason: String,
)

class AiSearchRepository(
    private val duaRepository: DuaRepository,
    private val memoryRepository: AiMemoryRepository,
    private val searchCacheDao: AiSearchCacheDao,
    private val prefsRepo: UserPreferencesRepository,
    private val aiProvider: AIProvider,
    private val moshi: Moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build(),
) {
    private val cacheAdapter = moshi.adapter(CachedAiSearchEnvelope::class.java)

    suspend fun search(
        rawQuery: String,
        nowMs: Long = System.currentTimeMillis(),
    ): AiSearchOutcome = withContext(Dispatchers.IO) {
        val normalizedKey = normalizeQueryKey(rawQuery)
        if (normalizedKey.isBlank()) {
            return@withContext AiSearchOutcome.Error("AI সার্চের জন্য কিছু লিখুন।")
        }

        val verifiedDuas = duaRepository.getVerifiedDuas()
        val duaById = verifiedDuas.associateBy { it.id }

        // 1. Check 7-day Room cache first (never serve stale empty cache entries)
        val cached = searchCacheDao.getByQueryKey(normalizedKey)
        if (cached != null && (nowMs - cached.createdAt) < CACHE_TTL_MS) {
            val decoded = runCatching { cacheAdapter.fromJson(cached.resultsJson) }.getOrNull()
            if (decoded != null) {
                val hydrated = hydrateAndFilterVerified(decoded.results, duaById)
                if (hydrated.isNotEmpty()) {
                    return@withContext AiSearchOutcome.Success(items = hydrated, fromCache = true)
                }
            }
        }

        // 2. Verify AI provider settings
        val aiSettings = prefsRepo.getAiSettingsSnapshot()
        if (!aiSettings.isConfigured) {
            return@withContext AiSearchOutcome.Error("AI সার্চের জন্য সেটিংস থেকে AI API কনফিগার করুন।")
        }
        val apiKey = prefsRepo.decryptApiKey(aiSettings)
        if (apiKey.isBlank()) {
            return@withContext AiSearchOutcome.Error("সঠিক AI API Key পাওয়া যায়নি।")
        }

        // 3. Build compact catalog index (max 150 else pre-filter top 100) + memory lines
        val catalogIndex = AiCatalogIndexBuilder.build(verifiedDuas, rawQuery)
        val memoryLines = memoryRepository.getPromptLines(maxItems = 16)

        val response = try {
            aiProvider.searchDuasWithAi(
                config = AiApiConfig(
                    protocol = aiSettings.protocol,
                    baseUrl = aiSettings.baseUrl,
                    apiKey = apiKey,
                    modelName = aiSettings.modelName,
                ),
                query = rawQuery.trim(),
                catalogIndex = catalogIndex,
                userMemoryLines = memoryLines,
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return@withContext AiSearchOutcome.Error("AI সার্চ সম্পন্ন করা যায়নি। দয়া করে আবার চেষ্টা করুন।")
        }

        when (response) {
            is AiSearchResponse.Success -> {
                val validMatches = response.matches
                    .filter { it.id in duaById }
                    .take(8)
                // Only cache non-empty results so future catalog syncs or retries aren't poisoned
                if (validMatches.isNotEmpty()) {
                    val cacheItems = validMatches.map { CachedAiSearchItem(it.id, it.reason) }
                    val json = cacheAdapter.toJson(CachedAiSearchEnvelope(cacheItems))
                    searchCacheDao.upsertAndPrune(
                        entry = AiSearchCacheEntity(
                            queryKey = normalizedKey,
                            resultsJson = json,
                            createdAt = nowMs,
                        ),
                        minCreatedAt = nowMs - CACHE_TTL_MS,
                    )
                }
                AiSearchOutcome.Success(
                    items = validMatches.mapNotNull { m ->
                        duaById[m.id]?.let { AiRecommendedDuaItem(it, m.reason) }
                    },
                    fromCache = false,
                )
            }
            is AiSearchResponse.Failure -> AiSearchOutcome.Error(response.userSafeMessage)
        }
    }

    private fun hydrateAndFilterVerified(
        cachedItems: List<CachedAiSearchItem>,
        duaById: Map<String, DuaEntity>,
    ): List<AiRecommendedDuaItem> = cachedItems.mapNotNull { item ->
        duaById[item.id]?.let { dua ->
            AiRecommendedDuaItem(dua = dua, reason = item.reason)
        }
    }.take(8)

    companion object {
        const val CACHE_TTL_MS = 7L * 24L * 60L * 60L * 1000L

        fun normalizeQueryKey(raw: String): String =
            raw.trim().lowercase().replace(Regex("\\s+"), " ").take(160)
    }
}
