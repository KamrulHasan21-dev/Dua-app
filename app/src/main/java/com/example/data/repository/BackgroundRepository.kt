package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.local.db.BackgroundDao
import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DynamicBgType
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.local.prefs.WidgetConfig
import com.example.domain.model.ContextTimeSlot
import com.example.domain.recommendation.BackgroundSelectorEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

object BuiltInBackgroundCatalog {
    val INITIAL_BACKGROUNDS: List<BackgroundItemEntity> = listOf(
        BackgroundItemEntity(
            id = "bg_scenic_twilight",
            title = "রাতের তারাভরা পাহাড়",
            type = DynamicBgType.BUILT_IN_SCENIC,
            drawableName = "img_widget_twilight",
            categoryTags = "night,sleep,bedtime,istighfar,evening,dhikr",
            attribution = "Adaptive Dua Bundled Art",
            licenseInfo = "App Built-in Asset",
            createdAt = 1L,
        ),
        BackgroundItemEntity(
            id = "bg_scenic_dawn",
            title = "ভোরের কুয়াশাচ্ছন্ন মসজিদ",
            type = DynamicBgType.BUILT_IN_SCENIC,
            drawableName = "img_hero_mosque_dawn",
            categoryTags = "morning,waking,fajr,knowledge,work,gratitude",
            attribution = "Adaptive Dua Bundled Art",
            licenseInfo = "App Built-in Asset",
            createdAt = 2L,
        ),
        BackgroundItemEntity(
            id = "bg_grad_emerald_sanctuary",
            title = "সবুজ মিনার (Emerald)",
            type = DynamicBgType.GRADIENT,
            gradientStartHex = 0xFF07513FL,
            gradientEndHex = 0xFF123B59L,
            categoryTags = "quran,quranic,protection,friday,general,morning",
            attribution = "Adaptive Dua Palette",
            licenseInfo = "App Built-in Asset",
            createdAt = 3L,
        ),
        BackgroundItemEntity(
            id = "bg_grad_deep_twilight",
            title = "গভীর নীলাভ সন্ধ্যা",
            type = DynamicBgType.GRADIENT,
            gradientStartHex = 0xFF123B59L,
            gradientEndHex = 0xFF55536EL,
            categoryTags = "evening,night,sleep,dhikr,forgiveness",
            attribution = "Adaptive Dua Palette",
            licenseInfo = "App Built-in Asset",
            createdAt = 4L,
        ),
        BackgroundItemEntity(
            id = "bg_grad_horizon_travel",
            title = "দিগন্ত যাত্রা (Slate Horizon)",
            type = DynamicBgType.GRADIENT,
            gradientStartHex = 0xFF244B68L,
            gradientEndHex = 0xFF0B6B52L,
            categoryTags = "travel,commute,afternoon,routine,work",
            attribution = "Adaptive Dua Palette",
            licenseInfo = "App Built-in Asset",
            createdAt = 5L,
        ),
        BackgroundItemEntity(
            id = "bg_solid_midnight_slate",
            title = "সলিড মিডনাইট ব্লু",
            type = DynamicBgType.SOLID,
            solidColorHex = 0xFF244B68L,
            categoryTags = "minimal,daily,eating,routine,study",
            attribution = "Adaptive Dua Palette",
            licenseInfo = "App Built-in Asset",
            createdAt = 6L,
        ),
    )
}

@Serializable
private data class RemoteBackgroundManifestItem(
    val id: String = "",
    val title: String = "",
    val imageUrl: String = "",
    val categoryTags: String = "",
    val attribution: String = "",
    val licenseInfo: String = "",
)

sealed class OnlineBackgroundImportResult {
    data class Success(val count: Int, val message: String) : OnlineBackgroundImportResult()
    data class Error(val message: String) : OnlineBackgroundImportResult()
}

class BackgroundRepository(
    private val context: Context,
    private val backgroundDao: BackgroundDao,
    private val prefsRepo: UserPreferencesRepository,
    private val selectorEngine: BackgroundSelectorEngine = BackgroundSelectorEngine(),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    val allBackgrounds: Flow<List<BackgroundItemEntity>> = backgroundDao.observeAllBackgrounds()

    suspend fun ensureSeededIfFirstLaunch() {
        if (!prefsRepo.isBackgroundSeedInitialized() || backgroundDao.countBackgrounds() == 0) {
            backgroundDao.insertAll(BuiltInBackgroundCatalog.INITIAL_BACKGROUNDS)
            prefsRepo.markBackgroundSeedInitialized(true)
        }
    }

    suspend fun getAllBackgrounds(): List<BackgroundItemEntity> {
        ensureSeededIfFirstLaunch()
        return backgroundDao.getAllBackgrounds()
    }

    suspend fun selectAndApplyBackgroundForDua(
        dua: DuaEntity?,
        timeSlot: ContextTimeSlot,
        forceChange: Boolean = false,
    ): BackgroundItemEntity? {
        ensureSeededIfFirstLaunch()
        val catalog = backgroundDao.getAllBackgrounds()
        val cfg = prefsRepo.getWidgetConfigSnapshot()
        val effectiveMode = cfg.dynamicBackgroundMode

        val locked = catalog.firstOrNull { it.isLockedManual }
        if (locked != null) {
            applyBackgroundToWidgetConfig(locked, cfg)
            return locked
        }

        if (!forceChange && !cfg.autoChangeBackgroundWithDua) {
            return catalog.firstOrNull { it.id == cfg.activeBackgroundId }
        }

        val chosen = selectorEngine.selectBackground(
            catalog = catalog,
            dua = dua,
            timeSlot = timeSlot,
            mode = effectiveMode,
            preferredCategoryFilter = cfg.manualCategory,
            excludeBackgroundId = if (forceChange) cfg.activeBackgroundId else null,
        ) ?: return null

        applyBackgroundToWidgetConfig(chosen, cfg)
        return chosen
    }

    suspend fun selectAndLockBackground(background: BackgroundItemEntity, lock: Boolean) {
        if (lock) {
            backgroundDao.setManualLock(background.id, true)
        } else {
            backgroundDao.clearAllLocks()
        }
        val cfg = prefsRepo.getWidgetConfigSnapshot()
        applyBackgroundToWidgetConfig(
            background.copy(isLockedManual = lock),
            cfg.copy(
                dynamicBackgroundMode = if (lock) BackgroundUpdateMode.MANUAL else cfg.dynamicBackgroundMode,
            ),
        )
    }

    suspend fun toggleFavorite(background: BackgroundItemEntity) {
        backgroundDao.updateFavorite(background.id, !background.isFavorite)
    }

    suspend fun applyBackgroundToWidgetConfig(bg: BackgroundItemEntity, currentConfig: WidgetConfig? = null) {
        val base = currentConfig ?: prefsRepo.getWidgetConfigSnapshot()
        val updated = when (bg.type) {
            DynamicBgType.BUILT_IN_SCENIC -> {
                val type = if (bg.drawableName == "img_hero_mosque_dawn") {
                    WidgetBackgroundType.SCENIC_DAWN
                } else {
                    WidgetBackgroundType.SCENIC_TWILIGHT
                }
                base.copy(backgroundType = type, activeBackgroundId = bg.id)
            }
            DynamicBgType.GRADIENT -> base.copy(
                backgroundType = WidgetBackgroundType.GRADIENT,
                gradientStartHex = bg.gradientStartHex ?: 0xFF123B59L,
                gradientEndHex = bg.gradientEndHex ?: 0xFF55536EL,
                activeBackgroundId = bg.id,
            )
            DynamicBgType.SOLID -> base.copy(
                backgroundType = WidgetBackgroundType.SOLID,
                solidColorHex = bg.solidColorHex ?: 0xFF244B68L,
                activeBackgroundId = bg.id,
            )
            DynamicBgType.ONLINE_IMPORTED, DynamicBgType.USER_PHOTO -> {
                val cached = bg.localCachePath?.takeIf { File(it).exists() }
                if (cached != null) {
                    base.copy(
                        backgroundType = WidgetBackgroundType.CUSTOM_IMAGE,
                        customImagePath = cached,
                        activeBackgroundId = bg.id,
                    )
                } else {
                    // Clean built-in fallback if offline cache unavailable
                    base.copy(
                        backgroundType = WidgetBackgroundType.SCENIC_TWILIGHT,
                        activeBackgroundId = "bg_scenic_twilight",
                    )
                }
            }
            else -> base.copy(backgroundType = WidgetBackgroundType.SCENIC_TWILIGHT, activeBackgroundId = bg.id)
        }
        prefsRepo.saveWidgetConfig(updated)
    }

    suspend fun importOnlineImageUrl(
        rawUrl: String,
        title: String,
        categoryTags: String,
        attribution: String,
        licenseInfo: String,
    ): OnlineBackgroundImportResult = withContext(Dispatchers.IO) {
        val parsed = rawUrl.trim().toHttpUrlOrNull()
        if (parsed == null || parsed.scheme != "https") {
            return@withContext OnlineBackgroundImportResult.Error("সঠিক HTTPS ইমেজ URL দিন।")
        }
        if (attribution.isBlank() || licenseInfo.isBlank()) {
            return@withContext OnlineBackgroundImportResult.Error("কপিরাইট ও লাইসেন্স তথ্য (Attribution & License) দিন।")
        }

        val id = "bg_online_${parsed.toString().hashCode().toUInt().toString(16)}"
        val cachedPath = downloadAndCacheOptimizedImage(parsed.toString(), "$id.jpg")
            ?: return@withContext OnlineBackgroundImportResult.Error("ছবি ডাউনলোড বা অপ্টিমাইজ করা যায়নি।")

        val item = BackgroundItemEntity(
            id = id,
            title = title.trim().ifEmpty { "অনলাইন ব্যাকগ্রাউন্ড" },
            type = DynamicBgType.ONLINE_IMPORTED,
            imageUrl = parsed.toString(),
            localCachePath = cachedPath,
            categoryTags = categoryTags.trim().ifEmpty { "general,scenic" },
            attribution = attribution.trim(),
            licenseInfo = licenseInfo.trim(),
        )
        backgroundDao.upsert(item)
        OnlineBackgroundImportResult.Success(1, "ব্যাকগ্রাউন্ড ডাউনলোড ও ক্যাশ করা হয়েছে")
    }

    suspend fun importOnlineManifestJson(manifestUrl: String): OnlineBackgroundImportResult =
        withContext(Dispatchers.IO) {
            val parsed = manifestUrl.trim().toHttpUrlOrNull()
            if (parsed == null || parsed.scheme != "https") {
                return@withContext OnlineBackgroundImportResult.Error("সঠিক HTTPS ম্যানিফেস্ট URL দিন।")
            }
            return@withContext try {
                val req = Request.Builder().url(parsed).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext OnlineBackgroundImportResult.Error("HTTP ${resp.code} ত্রুটি।")
                    }
                    val body = resp.body?.string().orEmpty()
                    val items = json.decodeFromString<List<RemoteBackgroundManifestItem>>(body)
                    var importedCount = 0
                    for (item in items) {
                        val imgUrl = item.imageUrl.trim().toHttpUrlOrNull() ?: continue
                        if (imgUrl.scheme != "https" || item.licenseInfo.isBlank()) continue
                        val id = item.id.trim().ifEmpty { "bg_net_${imgUrl.toString().hashCode().toUInt().toString(16)}" }
                        val existing = backgroundDao.getBackgroundById(id)
                        val existingValidCache = existing?.localCachePath?.takeIf { File(it).exists() }
                        val localPath = existingValidCache
                            ?: downloadAndCacheOptimizedImage(imgUrl.toString(), "$id.jpg")
                            ?: continue
                        backgroundDao.upsert(
                            BackgroundItemEntity(
                                id = id,
                                title = item.title.trim().ifEmpty { "অনলাইন দৃশ্য" },
                                type = DynamicBgType.ONLINE_IMPORTED,
                                imageUrl = imgUrl.toString(),
                                localCachePath = localPath,
                                categoryTags = item.categoryTags.trim(),
                                attribution = item.attribution.trim().ifEmpty { "Online Source" },
                                licenseInfo = item.licenseInfo.trim(),
                            ),
                        )
                        importedCount++
                    }
                    if (importedCount == 0) {
                        OnlineBackgroundImportResult.Error("বৈধ লাইসেন্সসহ কোনো ব্যাকগ্রাউন্ড পাওয়া যায়নি।")
                    } else {
                        OnlineBackgroundImportResult.Success(importedCount, "$importedCount টি ব্যাকগ্রাউন্ড যুক্ত হয়েছে")
                    }
                }
            } catch (_: Exception) {
                OnlineBackgroundImportResult.Error("নেটওয়ার্ক বা ম্যানিফেস্ট পার্সিং ব্যর্থ হয়েছে।")
            }
        }

    suspend fun registerUserPhotoBackground(localFilePath: String, title: String = "কাস্টম গ্যালারি ছবি"): BackgroundItemEntity {
        val id = "bg_user_${System.currentTimeMillis()}"
        val item = BackgroundItemEntity(
            id = id,
            title = title,
            type = DynamicBgType.USER_PHOTO,
            localCachePath = localFilePath,
            categoryTags = "custom,personal",
            attribution = "User Photo Picker",
            licenseInfo = "Personal Device Media",
        )
        backgroundDao.upsert(item)
        return item
    }

    private fun downloadAndCacheOptimizedImage(url: String, fileName: String): String? {
        return try {
            val req = Request.Builder().url(url).get().build()
            val bytes = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val len = resp.body?.contentLength() ?: -1L
                if (len > MAX_DOWNLOAD_BYTES) return null
                resp.body?.bytes()
            } ?: return null

            if (bytes.size > MAX_DOWNLOAD_BYTES) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 900 || bounds.outHeight / sample > 900) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null

            val dir = File(context.filesDir, "bg_cache").apply { mkdirs() }
            val outFile = File(dir, fileName)
            FileOutputStream(outFile).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            bmp.recycle()
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024 // 8 MB safety cap
    }
}
