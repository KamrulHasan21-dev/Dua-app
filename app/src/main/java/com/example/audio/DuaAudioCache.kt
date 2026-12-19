package com.example.audio

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import java.io.File

/**
 * Shared 100 MB LRU SimpleCache for offline repeat playback of dua audio URLs.
 */
@OptIn(UnstableApi::class)
object DuaAudioCache {

    const val MAX_CACHE_BYTES: Long = 100L * 1024L * 1024L
    private const val CACHE_DIR_NAME = "dua_audio_cache"

    @Volatile
    private var cache: SimpleCache? = null

    fun getInstance(context: Context): SimpleCache {
        return cache ?: synchronized(this) {
            cache ?: run {
                val appCtx = context.applicationContext
                val dir = File(appCtx.cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
                val evictor = LeastRecentlyUsedCacheEvictor(MAX_CACHE_BYTES)
                val dbProvider = StandaloneDatabaseProvider(appCtx)
                SimpleCache(dir, evictor, dbProvider).also { cache = it }
            }
        }
    }

    fun buildDataSourceFactory(context: Context): DataSource.Factory {
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setUserAgent("AdaptiveDua-Android/1.0")
        return CacheDataSource.Factory()
            .setCache(getInstance(context))
            .setUpstreamDataSourceFactory(httpFactory)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun cacheUsageBytes(context: Context): Long = runCatching {
        val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
        if (!dir.exists()) return@runCatching 0L
        dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }.getOrDefault(0L)

    fun clearCache(context: Context) {
        runCatching {
            val current = cache
            if (current != null) {
                current.keys.toList().forEach { key ->
                    runCatching { current.removeResource(key) }
                }
            } else {
                val dir = File(context.applicationContext.cacheDir, CACHE_DIR_NAME)
                if (dir.exists()) dir.deleteRecursively()
            }
        }
    }
}
