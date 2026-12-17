package com.example.data.remote

import kotlinx.coroutines.delay
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

interface UmmahApiService {
    @GET("api/duas")
    suspend fun getAllDuas(): Response<ResponseBody>

    @GET("api/duas")
    suspend fun getDuasPage(@Query("page") page: Int): Response<ResponseBody>

    @GET("api/duas/categories")
    suspend fun getCategories(): Response<ResponseBody>

    @GET("api/duas/random")
    suspend fun getRandomDua(): Response<ResponseBody>

    @GET("api/duas/search")
    suspend fun searchDuas(@Query("q") query: String): Response<ResponseBody>

    @GET("api/duas/category/{category}")
    suspend fun getDuasByCategory(@Path("category") category: String): Response<ResponseBody>

    @GET("api/duas/{id}")
    suspend fun getDuaById(@Path("id") id: String): Response<ResponseBody>
}

sealed class UmmahApiFetchResult<out T> {
    data class Success<T>(val value: T) : UmmahApiFetchResult<T>()
    data class Error(val message: String, val isRateLimited: Boolean = false) : UmmahApiFetchResult<Nothing>()
}

/**
 * Retrofit + OkHttp client for UmmahAPI (https://ummahapi.com/).
 * Requires zero user registration or API keys; enforces client-side rate-limit pacing
 * and bounded exponential retry on 429 / 5xx / transient IO errors.
 */
class UmmahApiClient(
    baseUrl: String = BASE_URL,
    okHttpClient: OkHttpClient = defaultOkHttpClient(),
) {
    private val service: UmmahApiService = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .build()
        .create(UmmahApiService::class.java)

    private val requestTimestamps = ArrayDeque<Long>()
    private val rateLock = Any()

    suspend fun fetchAllDuas(): UmmahApiFetchResult<List<UmmahDuaDto>> {
        val collected = mutableListOf<UmmahDuaDto>()
        val firstRaw = when (val res = executeWithRetry { service.getAllDuas() }) {
            is UmmahApiFetchResult.Success -> res.value
            is UmmahApiFetchResult.Error -> return res
        }
        val firstPage = try {
            UmmahApiParser.parseDuasListResponse(firstRaw)
        } catch (_: Exception) {
            return UmmahApiFetchResult.Error("UmmahAPI ডেটা পার্স করা যায়নি।")
        }
        collected.addAll(firstPage.duas)

        // Follow pagination only if provider explicitly indicates additional pages
        var nextPage = firstPage.nextPage
        var guard = 0
        while (nextPage != null && guard < 25) {
            guard++
            val pageNum = nextPage
            val pageRaw = when (val res = executeWithRetry { service.getDuasPage(pageNum) }) {
                is UmmahApiFetchResult.Success -> res.value
                is UmmahApiFetchResult.Error -> break
            }
            val parsed = runCatching { UmmahApiParser.parseDuasListResponse(pageRaw) }.getOrNull() ?: break
            if (parsed.duas.isEmpty()) break
            collected.addAll(parsed.duas)
            nextPage = parsed.nextPage?.takeIf { it > pageNum }
        }

        return UmmahApiFetchResult.Success(collected.distinctBy { it.id })
    }

    suspend fun fetchCategories(): UmmahApiFetchResult<List<UmmahCategoryDto>> {
        return when (val res = executeWithRetry { service.getCategories() }) {
            is UmmahApiFetchResult.Success -> {
                try {
                    UmmahApiFetchResult.Success(UmmahApiParser.parseCategoriesResponse(res.value))
                } catch (_: Exception) {
                    UmmahApiFetchResult.Error("ক্যাটাগরি তালিকা পার্স করা যায়নি।")
                }
            }
            is UmmahApiFetchResult.Error -> res
        }
    }

    suspend fun fetchByCategory(category: String): UmmahApiFetchResult<List<UmmahDuaDto>> {
        val clean = category.trim()
        if (clean.isEmpty()) return UmmahApiFetchResult.Error("ক্যাটাগরি খালি রাখা যাবে না।")
        return when (val res = executeWithRetry { service.getDuasByCategory(clean) }) {
            is UmmahApiFetchResult.Success -> {
                try {
                    UmmahApiFetchResult.Success(UmmahApiParser.parseDuasListResponse(res.value).duas)
                } catch (_: Exception) {
                    UmmahApiFetchResult.Error("ক্যাটাগরির দোয়া পার্স করা যায়নি।")
                }
            }
            is UmmahApiFetchResult.Error -> res
        }
    }

    suspend fun searchDuas(query: String): UmmahApiFetchResult<List<UmmahDuaDto>> {
        val clean = query.trim()
        if (clean.isEmpty()) return UmmahApiFetchResult.Success(emptyList())
        return when (val res = executeWithRetry { service.searchDuas(clean) }) {
            is UmmahApiFetchResult.Success -> {
                try {
                    UmmahApiFetchResult.Success(UmmahApiParser.parseDuasListResponse(res.value).duas)
                } catch (_: Exception) {
                    UmmahApiFetchResult.Error("অনুসন্ধানের উত্তর পার্স করা যায়নি।")
                }
            }
            is UmmahApiFetchResult.Error -> res
        }
    }

    suspend fun fetchRandomDua(): UmmahApiFetchResult<UmmahDuaDto?> {
        return when (val res = executeWithRetry { service.getRandomDua() }) {
            is UmmahApiFetchResult.Success -> {
                try {
                    UmmahApiFetchResult.Success(UmmahApiParser.parseSingleDuaResponse(res.value))
                } catch (_: Exception) {
                    UmmahApiFetchResult.Error("র‍্যান্ডম দোয়া পার্স করা যায়নি।")
                }
            }
            is UmmahApiFetchResult.Error -> res
        }
    }

    suspend fun fetchDuaById(id: String): UmmahApiFetchResult<UmmahDuaDto?> {
        val clean = id.trim()
        if (clean.isEmpty()) return UmmahApiFetchResult.Error("দোয়া ID খালি রাখা যাবে না।")
        return when (val res = executeWithRetry { service.getDuaById(clean) }) {
            is UmmahApiFetchResult.Success -> {
                try {
                    UmmahApiFetchResult.Success(UmmahApiParser.parseSingleDuaResponse(res.value))
                } catch (_: Exception) {
                    UmmahApiFetchResult.Error("দোয়ার তথ্য পার্স করা যায়নি।")
                }
            }
            is UmmahApiFetchResult.Error -> res
        }
    }

    private suspend fun executeWithRetry(
        call: suspend () -> Response<ResponseBody>,
    ): UmmahApiFetchResult<String> {
        var attempt = 0
        var backoffMs = 500L
        while (attempt <= MAX_RETRIES) {
            paceRateLimit()
            try {
                val resp = call()
                val code = resp.code()
                if (resp.isSuccessful) {
                    val bodyStr = resp.body()?.string().orEmpty()
                    return UmmahApiFetchResult.Success(bodyStr)
                }
                if (code == 429) {
                    val retryAfterSec = resp.headers()["Retry-After"]?.toLongOrNull()?.coerceIn(1L, 10L)
                    val waitMs = if (retryAfterSec != null) retryAfterSec * 1000L else backoffMs
                    if (attempt == MAX_RETRIES) {
                        return UmmahApiFetchResult.Error(
                            message = "UmmahAPI রেট লিমিট পূর্ণ হয়েছে (HTTP 429)। কিছুক্ষণ পর আবার চেষ্টা করুন।",
                            isRateLimited = true,
                        )
                    }
                    delay(waitMs)
                } else if (code in 500..599 && attempt < MAX_RETRIES) {
                    delay(backoffMs)
                } else {
                    return UmmahApiFetchResult.Error("UmmahAPI সার্ভার ত্রুটি (HTTP $code)।")
                }
            } catch (_: IOException) {
                if (attempt == MAX_RETRIES) {
                    return UmmahApiFetchResult.Error("ইন্টারনেট সংযোগ পাওয়া যায়নি — অফলাইন ক্যাশ ব্যবহার হচ্ছে।")
                }
                delay(backoffMs)
            } catch (e: Exception) {
                return UmmahApiFetchResult.Error("অনুরোধ ব্যর্থ হয়েছে: ${e.localizedMessage ?: "Error"}")
            }
            attempt++
            backoffMs = (backoffMs * 2).coerceAtMost(2500L)
        }
        return UmmahApiFetchResult.Error("UmmahAPI সংযোগ ব্যর্থ হয়েছে।")
    }

    private suspend fun paceRateLimit() {
        var waitNeededMs = 0L
        synchronized(rateLock) {
            val now = System.currentTimeMillis()
            while (requestTimestamps.isNotEmpty() && now - requestTimestamps.first() > 60_000L) {
                requestTimestamps.removeFirst()
            }
            if (requestTimestamps.size >= MAX_REQUESTS_PER_MINUTE) {
                waitNeededMs = (60_000L - (now - requestTimestamps.first())).coerceIn(50L, 5000L)
            } else {
                requestTimestamps.addLast(now)
            }
        }
        if (waitNeededMs > 0L) {
            delay(waitNeededMs)
            synchronized(rateLock) {
                requestTimestamps.addLast(System.currentTimeMillis())
            }
        }
    }

    companion object {
        const val BASE_URL = "https://ummahapi.com/"
        const val DOCS_URL = "https://ummahapi.com/duas-api"
        private const val MAX_RETRIES = 2
        private const val MAX_REQUESTS_PER_MINUTE = 80

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
}
