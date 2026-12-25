package com.example

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaTranslationStatus
import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.WidgetConfig
import com.example.data.local.prefs.WidgetFontWeight
import com.example.data.local.prefs.WidgetLanguageMode
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiSelectionResponse
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.remote.UmmahApiClient
import com.example.data.remote.UmmahApiFetchResult
import com.example.data.remote.UmmahApiParser
import com.example.data.repository.BackgroundRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UmmahApiRepository
import com.example.data.repository.UmmahSyncOutcome
import com.example.data.security.SecretCrypto
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.RecommendationContext
import com.example.domain.recommendation.BackgroundSelectorEngine
import com.example.domain.recommendation.RecommendationEngine
import com.example.widget.AdaptiveDuaGlanceWidget
import com.example.widget.AdaptiveDuaWidgetReceiver
import com.example.widget.AdaptiveDuaWidgetReceiverLarge
import com.example.widget.AdaptiveDuaWidgetReceiverSmall
import com.example.widget.ResponsiveWidgetTier
import com.example.widget.WidgetLayoutSpec
import com.example.widget.WidgetPinHelper
import com.example.widget.WidgetTextFitter
import com.example.worker.RotationWorkerOutcome
import com.example.worker.WidgetRefreshScheduler
import com.example.worker.WidgetUpdateWorker
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xmlpull.v1.XmlPullParser
import java.io.IOException
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

private class ArchitectureTestCrypto : SecretCrypto {
    override fun encrypt(plainText: String): String =
        if (plainText.isBlank()) "" else "enc::$plainText"

    override fun decrypt(cipherPayload: String): String =
        if (cipherPayload.startsWith("enc::")) cipherPayload.removePrefix("enc::") else ""
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UmmahApiAndArchitectureTest {

    private fun readProviderAttributes(context: Context, xmlResId: Int): Map<String, String> {
        val attrs = mutableMapOf<String, String>()
        context.resources.getXml(xmlResId).use { parser ->
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "appwidget-provider") {
                    for (i in 0 until parser.attributeCount) {
                        attrs[parser.getAttributeName(i)] = parser.getAttributeValue(i)
                    }
                }
                event = parser.next()
            }
        }
        return attrs
    }

    private fun parseResizeMode(attrs: Map<String, String>): Int {
        val raw = attrs["resizeMode"].orEmpty()
        return if (raw.startsWith("0x")) raw.removePrefix("0x").toInt(16) else raw.toInt()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `all three widget providers expose expected sizes, resizeMode both, zero updatePeriodMillis, and combined count`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val smallInfo = context.packageManager.getReceiverInfo(
            ComponentName(context, AdaptiveDuaWidgetReceiverSmall::class.java),
            PackageManager.GET_META_DATA,
        )
        val smallXml = smallInfo.metaData?.getInt("android.appwidget.provider") ?: 0
        assertEquals(R.xml.adaptive_dua_widget_small_info, smallXml)
        val smallAttrs = readProviderAttributes(context, smallXml)
        assertEquals(AppWidgetProviderInfo.RESIZE_BOTH, parseResizeMode(smallAttrs))
        assertEquals("110.0dip", smallAttrs["minWidth"])
        assertEquals("110.0dip", smallAttrs["minHeight"])
        assertEquals("2", smallAttrs["targetCellWidth"])
        assertEquals("2", smallAttrs["targetCellHeight"])
        assertEquals("0", smallAttrs["updatePeriodMillis"])

        val mediumInfo = context.packageManager.getReceiverInfo(
            ComponentName(context, AdaptiveDuaWidgetReceiver::class.java),
            PackageManager.GET_META_DATA,
        )
        val mediumXml = mediumInfo.metaData?.getInt("android.appwidget.provider") ?: 0
        assertEquals(R.xml.adaptive_dua_widget_info, mediumXml)
        val mediumAttrs = readProviderAttributes(context, mediumXml)
        assertEquals(AppWidgetProviderInfo.RESIZE_BOTH, parseResizeMode(mediumAttrs))
        assertEquals("250.0dip", mediumAttrs["minWidth"])
        assertEquals("110.0dip", mediumAttrs["minHeight"])
        assertEquals("110.0dip", mediumAttrs["minResizeWidth"])
        assertEquals("100.0dip", mediumAttrs["minResizeHeight"])
        assertEquals("640.0dip", mediumAttrs["maxResizeWidth"])
        assertEquals("640.0dip", mediumAttrs["maxResizeHeight"])
        assertEquals("4", mediumAttrs["targetCellWidth"])
        assertEquals("2", mediumAttrs["targetCellHeight"])
        assertEquals("0", mediumAttrs["updatePeriodMillis"])

        val largeInfo = context.packageManager.getReceiverInfo(
            ComponentName(context, AdaptiveDuaWidgetReceiverLarge::class.java),
            PackageManager.GET_META_DATA,
        )
        val largeXml = largeInfo.metaData?.getInt("android.appwidget.provider") ?: 0
        assertEquals(R.xml.adaptive_dua_widget_large_info, largeXml)
        val largeAttrs = readProviderAttributes(context, largeXml)
        assertEquals(AppWidgetProviderInfo.RESIZE_BOTH, parseResizeMode(largeAttrs))
        assertEquals("250.0dip", largeAttrs["minWidth"])
        assertEquals("250.0dip", largeAttrs["minHeight"])
        assertEquals("4", largeAttrs["targetCellWidth"])
        assertEquals("4", largeAttrs["targetCellHeight"])
        assertEquals("0", largeAttrs["updatePeriodMillis"])

        // Verify WidgetPinHelper.getActiveWidgetCount sums across all three providers
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val shadowAwm = Shadows.shadowOf(appWidgetManager)
        shadowAwm.createWidgets(AdaptiveDuaWidgetReceiverSmall::class.java, android.R.layout.simple_list_item_1, 1)
        shadowAwm.createWidgets(AdaptiveDuaWidgetReceiver::class.java, android.R.layout.simple_list_item_1, 2)
        shadowAwm.createWidgets(AdaptiveDuaWidgetReceiverLarge::class.java, android.R.layout.simple_list_item_1, 1)
        assertEquals(4, WidgetPinHelper.getActiveWidgetCount(context))

        val minimalCell = WidgetLayoutSpec.fromSize(context, DpSize(110.dp, 100.dp), WidgetConfig())
        assertEquals(ResponsiveWidgetTier.COMPACT, minimalCell.tier)
        assertTrue("Compact bar remains visible at 24dp without clipping", minimalCell.showBottomActions)
        assertTrue("Like/Dislike stay accessible on compact widget", minimalCell.showLikeDislikeControls)

        val largeCell = WidgetLayoutSpec.fromSize(context, DpSize(340.dp, 260.dp), WidgetConfig())
        assertEquals(ResponsiveWidgetTier.EXPANDED, largeCell.tier)
        assertTrue(largeCell.showBottomActions)
        assertTrue(largeCell.showSourceReference)
    }

    @Test
    fun `widget refresh scheduler enqueues 20m offline rotation without battery or network constraints and cancels legacy works`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        val wm = WorkManager.getInstance(context)

        WidgetRefreshScheduler.cancelLegacyWork(context)
        WidgetRefreshScheduler.scheduleRotation(context)

        val infos = wm.getWorkInfosForUniqueWork(WidgetRefreshScheduler.ROTATION_WORK_NAME).get()
        assertEquals(1, infos.size)
        val info = infos.first()
        assertTrue(info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.RUNNING)
        assertFalse(info.constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.NOT_REQUIRED, info.constraints.requiredNetworkType)
        assertEquals(20L * 60_000L, info.periodicityInfo?.repeatIntervalMillis)
        assertEquals(5L * 60_000L, info.periodicityInfo?.flexIntervalMillis)

        WidgetRefreshScheduler.cancelRotation(context)
        val afterCancel = wm.getWorkInfosForUniqueWork(WidgetRefreshScheduler.ROTATION_WORK_NAME).get()
        assertTrue(afterCancel.isEmpty() || afterCancel.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun `widget update worker rotation honors widget count, manual lock, 19m throttle, history avoidance, and category weighting`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<AdaptiveDuaApplication>()
        app.duaRepository.restoreVerifiedSeedDuas()
        app.backgroundRepository.ensureSeededIfFirstLaunch()
        app.duaRepository.resetLearningData()
        app.prefsRepository.clearManualPin()
        app.prefsRepository.saveWidgetConfig(WidgetConfig(backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED))
        app.prefsRepository.saveLastRotationAt(0L)

        val baseTime = 1_700_000_000_000L

        // 1. No active widgets -> skips cleanly
        val noWidgets = WidgetUpdateWorker.executeRotation(
            app = app,
            nowMs = baseTime,
            updateWidgets = false,
            activeWidgetCount = 0,
        )
        assertEquals(RotationWorkerOutcome.SkippedNoWidgets, noWidgets)

        // 2. Manual pin -> skips rotation
        app.prefsRepository.setActiveDua("baqarah_201_rabbana", "Manual", "MANUAL", manualPin = true)
        val manualPinned = WidgetUpdateWorker.executeRotation(
            app = app,
            nowMs = baseTime,
            updateWidgets = false,
            activeWidgetCount = 1,
        )
        assertEquals(RotationWorkerOutcome.SkippedManualLock, manualPinned)
        app.prefsRepository.clearManualPin()

        // 3. BackgroundUpdateMode.MANUAL -> skips rotation
        app.prefsRepository.saveWidgetConfig(WidgetConfig(backgroundMode = BackgroundUpdateMode.MANUAL))
        val manualMode = WidgetUpdateWorker.executeRotation(
            app = app,
            nowMs = baseTime,
            updateWidgets = false,
            activeWidgetCount = 1,
        )
        assertEquals(RotationWorkerOutcome.SkippedManualLock, manualMode)
        app.prefsRepository.saveWidgetConfig(WidgetConfig(backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED))

        // 4. < 19 min throttle -> skips rotation
        app.prefsRepository.saveLastRotationAt(baseTime - 10L * 60_000L)
        val tooSoon = WidgetUpdateWorker.executeRotation(
            app = app,
            nowMs = baseTime,
            updateWidgets = false,
            activeWidgetCount = 1,
        )
        assertEquals(RotationWorkerOutcome.SkippedTooSoon, tooSoon)

        // 5. >= 19 min -> picks local verified dua avoiding last 5 shown & updates lastRotationAt
        val seedIds = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.map { it.id }
        val recentFive = seedIds.take(5)
        recentFive.forEach { id ->
            app.duaRepository.recordRecommendation(id, "MORNING", "LOCAL", "history")
        }
        val expectedRemaining = seedIds.drop(5).toSet()
        app.prefsRepository.saveLastRotationAt(baseTime - 20L * 60_000L)

        val rotated = WidgetUpdateWorker.executeRotation(
            app = app,
            nowMs = baseTime,
            updateWidgets = false,
            activeWidgetCount = 1,
            random = Random(42),
        )
        assertTrue(rotated is RotationWorkerOutcome.Rotated)
        val pickedId = (rotated as RotationWorkerOutcome.Rotated).duaId
        assertTrue("Rotated dua ($pickedId) must avoid last 5 shown", pickedId in expectedRemaining)
        assertEquals(pickedId, app.prefsRepository.getActiveDuaIdSnapshot())
        assertEquals(baseTime, app.prefsRepository.getLastRotationAtSnapshot())

        // 6. Positive category weight increases selection probability cleanly
        val duaA = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first { it.category == "Quranic Duas" }
        val duaB = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first { it.category == "Morning" }
        val profiles = listOf(
            PreferenceProfileEntity(category = "Quranic Duas", score = 3.0, likeCount = 8, dislikeCount = 0),
            PreferenceProfileEntity(category = "Morning", score = -2.0, likeCount = 0, dislikeCount = 4),
        )
        var quranicCount = 0
        val sampler = Random(99)
        repeat(100) {
            if (WidgetUpdateWorker.pickNextLocalDua(listOf(duaA, duaB), profiles, random = sampler).id == duaA.id) {
                quranicCount++
            }
        }
        assertTrue("Positive category profile should be favored ($quranicCount/100)", quranicCount > 70)
    }

    @Test
    fun `library search matches bengali, english, transliteration, and diacritic-stripped arabic queries`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context, ArchitectureTestCrypto())
        val duaRepo = DuaRepository(db.duaDao(), db.feedbackDao(), db.usageAndSyncDao(), prefs)
        try {
            db.duaDao().insertAll(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS)

            // Sanity on normalizer
            assertEquals("ربنا اتنا", DuaEntity.normalizeForSearch("رَبَّنَا آتِنَا"))
            assertEquals("good in both", DuaEntity.normalizeForSearch("  Good   in   BOTH "))

            val queries = listOf(
                "রাব্বানা",
                "rabbana",
                "good in both",
                "ربنا",
            )
            for (q in queries) {
                val results = duaRepo.getPagedCatalogDuas(
                    query = q,
                    category = null,
                    favoritesOnly = false,
                    verifiedOnly = false,
                    limit = 30,
                    offset = 0,
                )
                assertTrue(
                    "Query '$q' must match baqarah_201_rabbana (found: ${results.map { it.id }})",
                    results.any { it.id == "baqarah_201_rabbana" },
                )
            }
        } finally {
            db.close()
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `widget text fitter measures baqarah_201_rabbana with StaticLayout across real widget sizes and bounds bitmaps`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dua = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first { it.id == "baqarah_201_rabbana" }
        val config = WidgetConfig(
            showArabic = true,
            showBengaliPronunciation = true,
            showBengaliMeaning = true,
            showEnglishTranslation = false,
            arabicTextSizeSp = 22f,
            textSizeSp = 14f,
            lineSpacingMultiplier = 1.32f,
        )

        val sizes = listOf(
            DpSize(338.dp, 165.dp),
            DpSize(250.dp, 110.dp),
            DpSize(110.dp, 100.dp),
        )
        for (widgetSize in sizes) {
            val fitResult = WidgetTextFitter.fit(context, widgetSize, config, dua)
            val spec = fitResult.spec
            assertTrue(
                "At $widgetSize fitted height (${spec.fittedContentHeightPx}px) must <= available (${spec.availableContentHeightPx}px) or overflow flag set",
                spec.fittedContentHeightPx <= spec.availableContentHeightPx || spec.isContentOverflowing,
            )
            assertTrue(spec.arabicMaxLines >= 1)
            assertTrue(spec.pronunciationMaxLines >= 1)
            assertTrue(spec.bengaliMaxLines >= 1)
            assertTrue(spec.showBottomActions && spec.showLikeDislikeControls)

            val textBmp = AdaptiveDuaGlanceWidget.renderTextSectionsBitmap(fitResult)
            assertNotNull("Text bitmap should render for $widgetSize", textBmp)
            assertTrue(
                "Text bitmap memory (${textBmp!!.allocationByteCount}) must stay under RemoteViews limit",
                textBmp.allocationByteCount <= 700_000,
            )
        }

        // Verify lineSpacingMultiplier genuinely changes StaticLayout measured height when multi-line & unshrunk
        val spacingTestCfg = config.copy(arabicTextSizeSp = 16f, textSizeSp = 12f)
        val tightFit = WidgetTextFitter.fit(
            context,
            DpSize(220.dp, 360.dp),
            spacingTestCfg.copy(lineSpacingMultiplier = 1.15f),
            dua,
        )
        val wideFit = WidgetTextFitter.fit(
            context,
            DpSize(220.dp, 360.dp),
            spacingTestCfg.copy(lineSpacingMultiplier = 1.55f),
            dua,
        )
        assertEquals(1.15f, tightFit.spec.lineSpacingMultiplier, 0.01f)
        assertEquals(1.55f, wideFit.spec.lineSpacingMultiplier, 0.01f)
        assertTrue(
            "Wider lineSpacingMultiplier must increase measured content height",
            wideFit.spec.fittedContentHeightPx > tightFit.spec.fittedContentHeightPx,
        )

        // Verify system fontScale is respected by TypedValue.applyDimension(COMPLEX_UNIT_SP)
        val resConfig = android.content.res.Configuration(context.resources.configuration).apply {
            fontScale = 1.35f
        }
        val scaledContext = context.createConfigurationContext(resConfig)
        val scaledFit = WidgetTextFitter.fit(scaledContext, DpSize(338.dp, 165.dp), config, dua)
        val normalFit = WidgetTextFitter.fit(context, DpSize(338.dp, 165.dp), config, dua)
        assertTrue(
            "Larger system fontScale should shrink fitted font size or mark overflow while respecting bounds",
            scaledFit.spec.fittedContentHeightPx <= scaledFit.spec.availableContentHeightPx || scaledFit.spec.isContentOverflowing,
        )
        assertTrue(
            scaledFit.spec.arabicFontSizeSp <= normalFit.spec.arabicFontSizeSp || scaledFit.spec.isContentOverflowing,
        )

        // Verify background bitmap sizing, API >= 31 RGB_565 (no baked corners), and API < 31 baked corners
        val bgApi31 = AdaptiveDuaGlanceWidget.renderBackgroundBitmapForSize(
            context = context,
            config = config.copy(backgroundAlpha = 1.0f),
            widgetSize = DpSize(338.dp, 165.dp),
            sdkInt = 31,
        )
        assertEquals(android.graphics.Bitmap.Config.RGB_565, bgApi31.config)
        assertTrue(bgApi31.allocationByteCount <= 720_000)

        val bgApi29 = AdaptiveDuaGlanceWidget.renderBackgroundBitmapForSize(
            context = context,
            config = config.copy(backgroundAlpha = 1.0f, cornerRadiusDp = 22f),
            widgetSize = DpSize(338.dp, 165.dp),
            sdkInt = 29,
        )
        assertEquals(android.graphics.Bitmap.Config.ARGB_8888, bgApi29.config)
        assertEquals(0, android.graphics.Color.alpha(bgApi29.getPixel(0, 0)))
        assertTrue(bgApi29.allocationByteCount <= 720_000)
    }

    @Test
    fun `ummah api parser parses documented fields without fabricating bengali translations`() {
        val raw = """
            {
              "success": true,
              "service": "duas",
              "data": [
                {
                  "id": 42,
                  "title": "For Travel Safety",
                  "category": "Travel",
                  "arabic": "سُبْحَانَ الَّذِي سَخَّرَ لَنَا هَٰذَا",
                  "transliteration": "Subhanal-ladhi sakhkhara lana hadha",
                  "translation": "Glory to Him who has subjected this to us",
                  "reference": "Quran 43:13"
                }
              ],
              "pagination": {
                "page": 1,
                "totalPages": 1
              }
            }
        """.trimIndent()

        val page = UmmahApiParser.parseDuasListResponse(raw)
        assertEquals(1, page.duas.size)
        val entity = UmmahApiParser.toDuaEntity(page.duas.first())

        assertEquals("ummah_42", entity.id)
        assertEquals("42", entity.remoteId)
        assertEquals(DuaSourceType.UMMAH_API, entity.sourceType)
        assertEquals(DuaTranslationStatus.ENGLISH_ONLY, entity.translationStatus)
        assertFalse(entity.hasApprovedBengaliTranslation)
        assertEquals("", entity.bengaliMeaning)
        assertEquals("", entity.bengaliPronunciation)
        assertEquals("Subhanal-ladhi sakhkhara lana hadha", entity.transliteration)
        assertEquals("Glory to Him who has subjected this to us", entity.englishTranslation)
        assertEquals("Glory to Him who has subjected this to us", entity.primaryDisplayMeaning(preferEnglishIfNoBengali = true))
        assertEquals("Quran 43:13", entity.sourceReference)
    }

    @Test
    fun `ummah api client handles all endpoints, pagination beyond 127, 429 retry, and offline failures`() = runBlocking {
        val attempts429 = AtomicInteger(0)
        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url
                val path = url.encodedPath
                val q = url.queryParameter("q")
                val pageParam = url.queryParameter("page")?.toIntOrNull()

                if (path == "/api/duas/random") {
                    if (attempts429.incrementAndGet() == 1) {
                        return@addInterceptor Response.Builder()
                            .request(chain.request())
                            .protocol(Protocol.HTTP_1_1)
                            .code(429)
                            .header("Retry-After", "0")
                            .message("Too Many Requests")
                            .body("{\"error\":\"rate limited\"}".toResponseBody())
                            .build()
                    }
                    val body = """{"success":true,"data":{"id":901,"title":"Random Guidance","category":"Guidance","arabic":"اللَّهُمَّ اهْدِنِي وَسَدِّدْنِي","transliteration":"Allahummahdini wa saddidni","translation":"O Allah, guide me and keep me steadfast","reference":"Sahih Muslim 2725"}}"""
                    return@addInterceptor Response.Builder()
                        .request(chain.request())
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body.toResponseBody())
                        .build()
                }

                val json = when {
                    path == "/api/duas/categories" -> """
                        {"success":true,"data":[{"slug":"morning","name":"Morning","count":20},{"slug":"travel","name":"Travel","count":12}]}
                    """.trimIndent()
                    path == "/api/duas/search" -> """
                        {"success":true,"data":[{"id":7,"title":"Search Hit","category":"Knowledge","arabic":"رَبِّ زِدْنِي عِلْمًا أَصِيلًا","transliteration":"Rabbi zidni ilma","translation":"My Lord, increase me in knowledge","reference":"Quran 20:114 (Search: $q)"}]}
                    """.trimIndent()
                    path.startsWith("/api/duas/category/") -> """
                        {"success":true,"data":[{"id":15,"title":"Travel Supplication","category":"Travel","arabic":"بِسْمِ اللَّهِ تَوَكَّلْتُ عَلَى اللَّهِ","transliteration":"Bismillahi tawakkaltu","translation":"In the name of Allah, I place my trust in Allah","reference":"Abi Dawud 5095"}]}
                    """.trimIndent()
                    path == "/api/duas/42" -> """
                        {"success":true,"data":{"id":42,"title":"Entry 42","category":"Morning","arabic":"أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ","transliteration":"Asbahna","translation":"We have reached morning","reference":"Muslim 2723"}}
                    """.trimIndent()
                    path == "/api/duas" && pageParam == null -> {
                        val items = (1..70).joinToString(",") { idx ->
                            """{"id":$idx,"title":"Dua $idx","category":"General","arabic":"سُبْحَانَ اللَّهِ رَقْم $idx وَبِحَمْدِهِ","transliteration":"Subhanallah $idx","translation":"Glory be to Allah $idx","reference":"Hisn al-Muslim $idx"}"""
                        }
                        """{"success":true,"data":[$items],"pagination":{"page":1,"totalPages":2}}"""
                    }
                    path == "/api/duas" && pageParam == 2 -> {
                        val items = (71..140).joinToString(",") { idx ->
                            """{"id":$idx,"title":"Dua $idx","category":"General","arabic":"الْحَمْدُ لِلَّهِ رَقْم $idx كَثِيرًا","transliteration":"Alhamdulillah $idx","translation":"Praise be to Allah $idx","reference":"Hisn al-Muslim $idx"}"""
                        }
                        """{"success":true,"data":[$items],"pagination":{"page":2,"totalPages":2}}"""
                    }
                    else -> """{"success":false}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()

        val client = UmmahApiClient(okHttpClient = mockHttp)

        val cats = client.fetchCategories()
        assertTrue(cats is UmmahApiFetchResult.Success)
        assertEquals(2, (cats as UmmahApiFetchResult.Success).value.size)

        val all = client.fetchAllDuas()
        assertTrue(all is UmmahApiFetchResult.Success)
        assertEquals(140, (all as UmmahApiFetchResult.Success).value.size)

        val random = client.fetchRandomDua()
        assertTrue(random is UmmahApiFetchResult.Success)
        assertEquals(2, attempts429.get())
        assertEquals("901", (random as UmmahApiFetchResult.Success).value?.id)

        val byCat = client.fetchByCategory("travel")
        assertTrue(byCat is UmmahApiFetchResult.Success)
        assertEquals("15", (byCat as UmmahApiFetchResult.Success).value.first().id)

        val search = client.searchDuas("knowledge")
        assertTrue(search is UmmahApiFetchResult.Success)
        assertEquals("7", (search as UmmahApiFetchResult.Success).value.first().id)

        val byId = client.fetchDuaById("42")
        assertTrue(byId is UmmahApiFetchResult.Success)
        assertEquals("42", (byId as UmmahApiFetchResult.Success).value?.id)

        val offlineClient = UmmahApiClient(
            okHttpClient = OkHttpClient.Builder()
                .addInterceptor { throw IOException("Network offline") }
                .build(),
        )
        val offlineRes = offlineClient.fetchAllDuas()
        assertTrue(offlineRes is UmmahApiFetchResult.Error)
    }

    @Test
    fun `ummah api repository syncs offline room cache, preserves approved bengali seeds, tracks checksums, and picks up provider additions`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val providerVersion = AtomicInteger(1)
        val seedSleepArabic = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first { it.id == "bukhari_6324_sleep" }.arabicText

        val mockHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val path = chain.request().url.encodedPath
                val body = when (path) {
                    "/api/duas/categories" -> """{"success":true,"data":[{"slug":"sleep","name":"Sleep"},{"slug":"protection","name":"Protection"}]}"""
                    "/api/duas" -> {
                        val v2Extra = if (providerVersion.get() >= 2) {
                            """,{"id":502,"title":"New Provider Dua","category":"Protection","arabic":"أَعُوذُ بِكَلِمَاتِ اللَّهِ التَّامَّاتِ مِنْ شَرِّ مَا خَلَقَ","transliteration":"A'udhu bi kalimatillahit-tammati","translation":"I seek refuge in the perfect words of Allah","reference":"Sahih Muslim 2708"}"""
                        } else ""
                        """
                        {
                          "success": true,
                          "data": [
                            {"id": 500, "title": "Sleep Duplicate", "category": "Sleep", "arabic": "$seedSleepArabic", "transliteration": "Bismika Allahumma amutu wa ahya", "translation": "In Your name O Allah I die and live", "reference": "Sahih al-Bukhari 6324"},
                            {"id": 501, "title": "Unique Ummah Entry", "category": "Protection", "arabic": "حَسْبِيَ اللَّهُ لَا إِلَٰهَ إِلَّا هُوَ عَلَيْهِ تَوَكَّلْتُ","transliteration":"Hasbiyallahu la ilaha illa Huwa","translation":"Allah is sufficient for me","reference":"Quran 9:129"}
                            $v2Extra
                          ]
                        }
                        """.trimIndent()
                    }
                    else -> """{"success":false}"""
                }
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(body.toResponseBody())
                    .build()
            }
            .build()

        try {
            db.duaDao().insertAll(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS)
            val repo = UmmahApiRepository(
                duaDao = db.duaDao(),
                usageAndSyncDao = db.usageAndSyncDao(),
                client = UmmahApiClient(okHttpClient = mockHttp),
            )

            val firstSync = repo.syncFullCatalog(force = true)
            assertTrue(firstSync is UmmahSyncOutcome.Success)
            val s1 = firstSync as UmmahSyncOutcome.Success
            assertEquals(1, s1.newlyAddedCount)
            assertEquals(1, s1.duplicateSkippedCount)
            assertEquals(2, s1.categoriesCount)

            val preservedSeed = db.duaDao().getAnyDuaById("bukhari_6324_sleep")
            assertNotNull(preservedSeed)
            assertTrue(preservedSeed!!.hasApprovedBengaliTranslation)

            val ummah501 = db.duaDao().getAnyDuaById("ummah_501")
            assertNotNull(ummah501)
            assertEquals(DuaTranslationStatus.ENGLISH_ONLY, ummah501!!.translationStatus)
            assertFalse(ummah501.hasApprovedBengaliTranslation)

            val skipRes = repo.syncFullCatalog(force = false)
            assertTrue(skipRes is UmmahSyncOutcome.SkippedFresh)

            providerVersion.set(2)
            val updateRes = repo.syncFullCatalog(force = false)
            assertTrue(updateRes is UmmahSyncOutcome.Success)
            assertEquals(1, (updateRes as UmmahSyncOutcome.Success).newlyAddedCount)
            assertNotNull(db.duaDao().getAnyDuaById("ummah_502"))

            val offlineRepo = UmmahApiRepository(
                duaDao = db.duaDao(),
                usageAndSyncDao = db.usageAndSyncDao(),
                client = UmmahApiClient(
                    okHttpClient = OkHttpClient.Builder().addInterceptor { throw IOException("Offline") }.build(),
                ),
            )
            val err = offlineRepo.syncFullCatalog(force = true)
            assertTrue(err is UmmahSyncOutcome.Error)
            assertNotNull(db.duaDao().getAnyDuaById("ummah_502"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `adaptive recommendation engine keeps still-relevant dua instead of forced rotation and supports ai keep action`() = runTest {
        val engine = RecommendationEngine()
        val duas = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS
        val morningCtx = RecommendationContext(
            hourOfDay = 8,
            dayOfWeek = Calendar.MONDAY,
            dayOfMonth = 15,
            timeSlot = ContextTimeSlot.MORNING,
            routineNote = "সকালে ঘুম থেকে উঠে পড়াশোনা",
            focusKeywords = "morning",
            preferredSleepHour = 22,
            preferredWakeHour = 5,
        )

        val initialDecision = engine.evaluateAdaptiveDecision(
            verifiedDuas = duas,
            context = morningCtx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED,
            manualCategory = "Morning",
            personalizationEnabled = true,
            currentActiveDuaId = null,
            userInitiatedRefresh = false,
        )!!
        assertTrue(initialDecision.shouldChange)

        val retainDecision = engine.evaluateAdaptiveDecision(
            verifiedDuas = duas,
            context = morningCtx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED,
            manualCategory = "Morning",
            personalizationEnabled = true,
            currentActiveDuaId = initialDecision.selectedResult.dua.id,
            userInitiatedRefresh = false,
        )!!
        assertFalse(retainDecision.shouldChange)
        assertEquals(initialDecision.selectedResult.dua.id, retainDecision.selectedResult.dua.id)

        val travelCtx = morningCtx.copy(
            hourOfDay = 15,
            timeSlot = ContextTimeSlot.AFTERNOON,
            routineNote = "যাত্রা শুরু করছি",
            focusKeywords = "travel,commute",
        )
        val switchDecision = engine.evaluateAdaptiveDecision(
            verifiedDuas = duas,
            context = travelCtx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED,
            manualCategory = "Morning",
            personalizationEnabled = true,
            currentActiveDuaId = initialDecision.selectedResult.dua.id,
            userInitiatedRefresh = false,
        )!!
        assertTrue(switchDecision.shouldChange)
        assertEquals("abidawud_5095_leaving_home", switchDecision.selectedResult.dua.id)

        val keepHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val json = """
                    {"choices":[{"message":{"role":"assistant","content":"{\"action\":\"keep\",\"selectedDuaId\":\"${initialDecision.selectedResult.dua.id}\",\"reason\":\"বর্তমান দোয়াটি এখনো উপযুক্ত\"}"}}]}
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()
        val provider = OpenAiCompatibleProvider(client = keepHttp)
        val aiRes = provider.selectVerifiedDuaId(
            config = AiApiConfig("OpenAI-Compatible", "https://api.openai.com/v1", "sk-key", "gpt-4o-mini"),
            context = morningCtx,
            candidates = duas,
            topPreferredCategory = null,
            currentDuaId = initialDecision.selectedResult.dua.id,
        )
        assertTrue(aiRes is AiSelectionResponse.Selected)
        assertTrue((aiRes as AiSelectionResponse.Selected).shouldKeepCurrent)
    }

    @Test
    fun `ai translation fallback caches distinct ai translation and reactions persist`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val prefs = UserPreferencesRepository(context, ArchitectureTestCrypto()).apply {
            markSeedInitialized(false)
            markBackgroundSeedInitialized(false)
            clearManualPin()
            setActiveDua("", "", "", manualPin = false)
            saveWidgetConfig(WidgetConfig())
            deleteAiApiConfig()
        }
        val aiHttp = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val json = """
                    {"choices":[{"message":{"role":"assistant","content":"{\"translation\":\"হে আল্লাহ, আমার জন্য যথেষ্ট\"}"}}]}
                """.trimIndent()
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(json.toResponseBody())
                    .build()
            }
            .build()
        val duaRepo = DuaRepository(db.duaDao(), db.feedbackDao(), db.usageAndSyncDao(), prefs)
        val bgRepo = BackgroundRepository(context, db.backgroundDao(), prefs, BackgroundSelectorEngine())
        val recRepo = RecommendationRepository(
            duaRepository = duaRepo,
            backgroundRepository = bgRepo,
            prefsRepo = prefs,
            localEngine = RecommendationEngine(),
            aiProvider = OpenAiCompatibleProvider(client = aiHttp),
        )
        try {
            duaRepo.restoreVerifiedSeedDuas()
            bgRepo.ensureSeededIfFirstLaunch()

            // 1. Typography config persistence
            val styledCfg = WidgetConfig(
                fontFamily = "Serif",
                fontWeight = WidgetFontWeight.BOLD,
                isItalic = true,
                lineSpacingMultiplier = 1.55f,
                languageMode = WidgetLanguageMode.ARABIC_BENGALI,
            )
            prefs.saveWidgetConfig(styledCfg)
            val loadedCfg = prefs.getWidgetConfigSnapshot()
            assertEquals("Serif", loadedCfg.fontFamily)
            assertEquals(WidgetFontWeight.BOLD, loadedCfg.fontWeight)
            assertTrue(loadedCfg.isItalic)
            assertEquals(1.55f, loadedCfg.lineSpacingMultiplier, 0.01f)
            assertEquals(WidgetLanguageMode.ARABIC_BENGALI, loadedCfg.languageMode)

            // 2. AI fallback translation on ENGLISH_ONLY dua never pretends to be scholar-approved Bengali
            val englishOnlyDua = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first().copy(
                id = "ummah_999",
                bengaliMeaning = "",
                translationStatus = DuaTranslationStatus.ENGLISH_ONLY,
                sourceType = DuaSourceType.UMMAH_API,
            )
            db.duaDao().insertOne(englishOnlyDua)
            prefs.saveAiApiConfig("OpenAI-Compatible", "https://api.openai.com/v1", "gpt-4o-mini", "sk-key", aiEnabled = true)

            val (translatedDua, notice) = recRepo.ensurePreferredLanguageTranslation(
                dua = englishOnlyDua,
                languageMode = WidgetLanguageMode.ARABIC_BENGALI,
            )
            assertNotNull(notice)
            assertFalse("AI translation must never overwrite scholar-approved status", translatedDua.hasApprovedBengaliTranslation)
            val (bnMeaning, isAi) = translatedDua.effectiveBengaliMeaning()
            assertEquals("হে আল্লাহ, আমার জন্য যথেষ্ট", bnMeaning)
            assertTrue("AI translation must carry explicit AI flag", isAi)

            // 3. Feedback reactions save reliably and report latest reaction per dua
            duaRepo.recordLike(translatedDua, ContextTimeSlot.MORNING.key)
            assertEquals(FeedbackActionType.LIKE, duaRepo.getLatestReactionForDua(translatedDua.id))
            duaRepo.recordDislike(translatedDua, ContextTimeSlot.MORNING.key)
            assertEquals(FeedbackActionType.DISLIKE, duaRepo.getLatestReactionForDua(translatedDua.id))

            // 4. Independent WidgetConfig flags trigger AI translation when selected language is missing
            val cfgEnglishMissing = WidgetConfig(
                showArabic = true,
                showBengaliMeaning = false,
                showBengaliPronunciation = false,
                showEnglishTranslation = true,
            )
            val duaMissingEnglish = englishOnlyDua.copy(id = "ummah_1000", englishTranslation = "")
            db.duaDao().insertOne(duaMissingEnglish)
            val (translatedEn, enNotice) = recRepo.ensurePreferredLanguageTranslation(duaMissingEnglish, cfgEnglishMissing)
            assertNotNull(enNotice)
            assertTrue(translatedEn.effectiveEnglishTranslation().second)
        } finally {
            db.close()
        }
    }
}
