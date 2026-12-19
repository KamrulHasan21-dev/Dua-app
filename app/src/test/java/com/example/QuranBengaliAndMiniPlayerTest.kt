package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AyahPlaybackController
import com.example.audio.AyahPlaybackPhase
import com.example.audio.AyahStepCommand
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.prefs.BengaliTranslatorOption
import com.example.data.local.prefs.PlayerBubbleSettings
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.VoiceSettings
import com.example.data.remote.sources.AlQuranCloudBengaliMeaningSource
import com.example.data.remote.sources.BengaliMeaningSource
import com.example.data.remote.sources.BengaliMeaningSourceChain
import com.example.data.remote.sources.BengaliSurahResult
import com.example.data.remote.sources.FawazAhmedBengaliMeaningSource
import com.example.data.remote.sources.QuranBengaliAudioSource
import com.example.data.remote.sources.QuranComBengaliMeaningSource
import com.example.data.repository.QuranRepository
import com.example.data.security.SecretCrypto
import com.example.ui.components.BubbleLayoutManager
import com.example.ui.components.FloatingAiBubbleOverlay
import com.example.ui.components.FloatingPlayerBubbleOverlay
import com.example.ui.components.PlayerSettingsModalSheet
import com.example.ui.theme.AdaptiveDuaTheme
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuranBengaliAndMiniPlayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // --- PART A: Unit Tests ---

    @Test
    fun `voiceSettings and playerBubbleSettings defaults match specification`() {
        val defaults = VoiceSettings()
        assertFalse(defaults.quranWithBengali)
        assertEquals(ReciterOption.DEFAULT_EDITION_ID, defaults.quranReciter)
        assertEquals(BengaliTranslatorOption.DEFAULT_ID, defaults.bengaliTranslatorId)
        assertEquals(1.0f, defaults.bengaliVoiceSpeed, 0.001f)
        assertEquals(400L, defaults.gapBetweenArabicAndBengaliMs)
        assertFalse(defaults.quranBnTtsHintSeen)

        val bubbleDefaults = PlayerBubbleSettings()
        assertFalse(bubbleDefaults.edgeRight) // Default player on LEFT edge opposite AI bubble
        assertEquals(0.72f, bubbleDefaults.yFraction, 0.001f)
    }

    @Test
    fun `sanitizeBengaliSpeed snaps to supported values`() {
        assertEquals(0.8f, VoiceSettings.sanitizeBengaliSpeed(0.5f), 0.001f)
        assertEquals(0.8f, VoiceSettings.sanitizeBengaliSpeed(0.8f), 0.001f)
        assertEquals(1.0f, VoiceSettings.sanitizeBengaliSpeed(0.95f), 0.001f)
        assertEquals(1.2f, VoiceSettings.sanitizeBengaliSpeed(1.5f), 0.001f)
    }

    @Test
    fun `decideBengaliSource prefers REAL audio over AI_TTS and NONE`() {
        val real = AyahPlaybackController.decideBengaliSource(
            realAudioUrlForAyah = "http://cdn.example.com/bn/1.mp3",
            hasBengaliText = true,
            bengaliTtsAvailable = true,
        )
        assertEquals(DuaAudioType.REAL, real.audioType)
        assertEquals("https://cdn.example.com/bn/1.mp3", real.realAudioUrl)
        assertEquals("বাংলা: আসল অডিও", real.labelBn)
        assertFalse(real.missingBengaliTtsHint)

        val tts = AyahPlaybackController.decideBengaliSource(
            realAudioUrlForAyah = null,
            hasBengaliText = true,
            bengaliTtsAvailable = true,
        )
        assertEquals(DuaAudioType.AI_TTS, tts.audioType)
        assertNull(tts.realAudioUrl)
        assertEquals("বাংলা: এআই ভয়েস", tts.labelBn)
        assertFalse(tts.missingBengaliTtsHint)

        val noneMissingVoice = AyahPlaybackController.decideBengaliSource(
            realAudioUrlForAyah = "",
            hasBengaliText = true,
            bengaliTtsAvailable = false,
        )
        assertEquals(DuaAudioType.NONE, noneMissingVoice.audioType)
        assertTrue(noneMissingVoice.missingBengaliTtsHint)

        val noneNoText = AyahPlaybackController.decideBengaliSource(
            realAudioUrlForAyah = null,
            hasBengaliText = false,
            bengaliTtsAvailable = false,
        )
        assertEquals(DuaAudioType.NONE, noneNoText.audioType)
        assertFalse(noneNoText.missingBengaliTtsHint)
    }

    @Test
    fun `state machine runs ARABIC to GAP to BENGALI to next ARABIC when enabled`() {
        val controller = AyahPlaybackController()
        val start = controller.configure(
            ayahNumbers = listOf(1, 2, 3),
            startIndex = 0,
            withBengali = true,
            repeatMode = QuranRepeatMode.NONE,
            gapMs = 400L,
            hasBengaliAudioForIndex = { true },
        )
        assertEquals(AyahStepCommand.PlayArabic(0, 1), start)
        assertEquals(AyahPlaybackPhase.ARABIC, controller.phase)

        val afterArabic = controller.onArabicCompleted()
        assertEquals(AyahStepCommand.WaitGap(0, 1, 400L), afterArabic)
        assertEquals(AyahPlaybackPhase.GAP, controller.phase)

        val afterGap = controller.onGapCompleted()
        assertEquals(AyahStepCommand.PlayBengali(0, 1), afterGap)
        assertEquals(AyahPlaybackPhase.BENGALI, controller.phase)

        val afterBengali = controller.onBengaliCompleted()
        assertEquals(AyahStepCommand.PlayArabic(1, 2), afterBengali)
        assertEquals(AyahPlaybackPhase.ARABIC, controller.phase)
    }

    @Test
    fun `bug reproduction - missing Bengali audio or TTS NEVER skips GAP or BENGALI on first or last ayah`() {
        val controller = AyahPlaybackController()
        controller.configure(
            ayahNumbers = listOf(1, 2),
            startIndex = 0,
            withBengali = true,
            repeatMode = QuranRepeatMode.NONE,
            gapMs = 400L,
            hasBengaliAudioForIndex = { false }, // simulate missing real audio & TTS
        )

        // First ayah must STILL step through GAP -> BENGALI -> next ARABIC
        assertEquals(AyahStepCommand.WaitGap(0, 1, 400L), controller.onArabicCompleted())
        assertEquals(AyahPlaybackPhase.GAP, controller.phase)
        assertEquals(AyahStepCommand.PlayBengali(0, 1), controller.onGapCompleted())
        assertEquals(AyahPlaybackPhase.BENGALI, controller.phase)
        assertEquals(AyahStepCommand.PlayArabic(1, 2), controller.onBengaliCompleted())

        // Last ayah must STILL step through GAP -> BENGALI before SurahCompleted
        assertEquals(AyahStepCommand.WaitGap(1, 2, 400L), controller.onArabicCompleted())
        assertEquals(AyahPlaybackPhase.GAP, controller.phase)
        assertEquals(AyahStepCommand.PlayBengali(1, 2), controller.onGapCompleted())
        assertEquals(AyahPlaybackPhase.BENGALI, controller.phase)
        assertEquals(AyahStepCommand.SurahCompleted(wrappedToStart = false), controller.onBengaliCompleted())
    }

    @Test
    fun `state machine plays Arabic only when quranWithBengali is false`() {
        val controller = AyahPlaybackController()
        controller.configure(
            ayahNumbers = listOf(1, 2),
            startIndex = 0,
            withBengali = false,
            repeatMode = QuranRepeatMode.NONE,
            gapMs = 400L,
            hasBengaliAudioForIndex = { true },
        )
        assertEquals(AyahStepCommand.PlayArabic(1, 2), controller.onArabicCompleted())
        assertEquals(AyahPlaybackPhase.ARABIC, controller.phase)
        assertEquals(AyahStepCommand.SurahCompleted(wrappedToStart = false), controller.onArabicCompleted())
        assertEquals(AyahPlaybackPhase.IDLE, controller.phase)
    }

    @Test
    fun `state machine handles repeat modes, prev and next, and lookahead`() {
        val controller = AyahPlaybackController()
        controller.configure(
            ayahNumbers = listOf(1, 2),
            startIndex = 0,
            withBengali = false,
            repeatMode = QuranRepeatMode.AYAH,
        )
        assertEquals(AyahStepCommand.PlayArabic(0, 1), controller.onArabicCompleted())
        assertEquals(AyahStepCommand.PlayArabic(1, 2), controller.nextAyah())
        assertEquals(AyahStepCommand.PlayArabic(0, 1), controller.prevAyah())

        controller.updateSettings(withBengali = false, repeatMode = QuranRepeatMode.SURAH, gapMs = 400L)
        assertEquals(AyahStepCommand.PlayArabic(1, 2), controller.onArabicCompleted())
        assertEquals(AyahStepCommand.SurahCompleted(wrappedToStart = true), controller.onArabicCompleted())

        assertEquals(listOf(1, 2), AyahPlaybackController.nextLookaheadIndices(0, 5, 2))
        assertEquals(listOf(4), AyahPlaybackController.nextLookaheadIndices(3, 5, 2))
        assertEquals(emptyList<Int>(), AyahPlaybackController.nextLookaheadIndices(4, 5, 2))
    }

    @Test
    fun `buildBengaliTtsCacheFileName differentiates ayah, voice, and speed`() {
        val normal = AyahPlaybackController.buildBengaliTtsCacheFileName(1, 2, "bn-BD-default", 1.0f)
        val fast = AyahPlaybackController.buildBengaliTtsCacheFileName(1, 2, "bn-BD-default", 1.2f)
        val otherAyah = AyahPlaybackController.buildBengaliTtsCacheFileName(1, 3, "bn-BD-default", 1.0f)
        val otherVoice = AyahPlaybackController.buildBengaliTtsCacheFileName(1, 2, "bn-IN-network", 1.0f)

        assertTrue(normal.endsWith(".wav"))
        assertNotEquals(normal, fast)
        assertNotEquals(normal, otherAyah)
        assertNotEquals(normal, otherVoice)
    }

    @Test
    fun `BengaliMeaningSourceChain falls back across providers and prefers real audio from any provider`() = runTest {
        val calls = mutableListOf<String>()
        val failingAlQuran = object : BengaliMeaningSource {
            override val providerName = "Al Quran Cloud"
            override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? {
                calls.add(providerName)
                return null
            }
        }
        val textOnlyQuranCom = object : BengaliMeaningSource {
            override val providerName = "Quran.com"
            override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? {
                calls.add(providerName)
                return BengaliSurahResult(
                    surahNumber = surahNumber,
                    textByAyah = mapOf(1 to "সমস্ত প্রশংসা আল্লাহর জন্য"),
                    audioUrlByAyah = emptyMap(),
                    translatorName = "মুহিউদ্দীন খান",
                    providerName = providerName,
                    editionId = "qc:161",
                )
            }
        }
        val fawazFallback = object : BengaliMeaningSource {
            override val providerName = "fawazahmed0"
            override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult? {
                calls.add(providerName)
                return BengaliSurahResult(
                    surahNumber = surahNumber,
                    textByAyah = mapOf(1 to "যাবতীয় প্রশংসা আল্লাহর"),
                    audioUrlByAyah = mapOf(1 to "https://audio.example.com/bn/1.mp3"),
                    translatorName = "জহুরুল হক",
                    providerName = providerName,
                    editionId = "fw:ben-zohurulhoque",
                )
            }
        }

        val chain = BengaliMeaningSourceChain(listOf(failingAlQuran, textOnlyQuranCom, fawazFallback))
        val result = chain.fetchBestForSurah(1, "bn.bengali")

        assertEquals(listOf("Al Quran Cloud", "Quran.com", "fawazahmed0"), calls)
        assertEquals("সমস্ত প্রশংসা আল্লাহর জন্য", result?.textByAyah?.get(1))
        assertEquals("https://audio.example.com/bn/1.mp3", result?.audioUrlByAyah?.get(1))
        assertTrue(result?.hasRealAudio == true)
        assertEquals("মুহিউদ্দীন খান (Quran.com)", result?.attributionLabelBn)
    }

    @Test
    fun `provider parsers handle Al Quran Cloud, Quran com, and fawazahmed0 JSON shapes defensively`() {
        val audioSource = QuranBengaliAudioSource()
        val editionJson = """
            {"code":200,"status":"OK","data":[
                {"identifier":"bn.bengali","language":"bn","format":"text"},
                {"identifier":"bn.audio_sample","language":"bn","format":"audio","extra":"ignored"}
            ]}
        """.trimIndent()
        assertEquals("bn.audio_sample", audioSource.parseAlQuranBengaliAudioEdition(editionJson))

        val alQuranBnSource = AlQuranCloudBengaliMeaningSource()
        val textEditions = alQuranBnSource.parseTextEditions(
            """{"code":200,"data":[{"identifier":"bn.bengali","language":"bn","format":"text","englishName":"Muhiuddin Khan"}]}""",
        )
        assertEquals(1, textEditions.size)
        assertEquals("মুহিউদ্দীন খান", textEditions.first().labelBn)

        val surahText = alQuranBnSource.parseSurahText(
            """{"code":200,"data":{"number":1,"ayahs":[{"numberInSurah":1,"text":"পরম করুণাময় অসীম দয়ালু আল্লাহর নামে"}]}}""",
            "bn.bengali",
        )
        assertEquals("পরম করুণাময় অসীম দয়ালু আল্লাহর নামে", surahText?.first?.get(1))

        val quranComBnSource = QuranComBengaliMeaningSource()
        val qcResources = quranComBnSource.parseTranslationResources(
            """{"translations":[{"id":161,"author_name":"মুহিউদ্দীন খান","language_name":"bengali"},{"id":20,"author_name":"Saheeh","language_name":"english"}]}""",
        )
        assertEquals(1, qcResources.size)
        assertEquals("qc:161", qcResources.first().id)

        val fawazSource = FawazAhmedBengaliMeaningSource()
        val chapterParsed = fawazSource.parseChapterJson(
            """{"chapter":[{"chapter":1,"verse":1,"text":"শুরু করছি আল্লাহর নামে"}]}""",
        )
        assertEquals("শুরু করছি আল্লাহর নামে", chapterParsed[1])
        val versesParsed = fawazSource.parseChapterJson(
            """{"verses":[{"chapter":1,"verse":2,"text":"সমস্ত প্রশংসা আল্লাহর"}]}""",
        )
        assertEquals("সমস্ত প্রশংসা আল্লাহর", versesParsed[2])
    }

    @Test
    fun `QuranRepository auto-backfills missing Bengali text when surah cache is Arabic-only`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val fakeCrypto = object : SecretCrypto {
                override fun encrypt(plainText: String): String = plainText
                override fun decrypt(cipherText: String): String = cipherText
            }
            val prefs = UserPreferencesRepository(context, fakeCrypto)
            val fakeSource = object : BengaliMeaningSource {
                override val providerName = "fawazahmed0"
                override suspend fun fetchSurah(surahNumber: Int, preferredEditionId: String?): BengaliSurahResult =
                    BengaliSurahResult(
                        surahNumber = surahNumber,
                        textByAyah = mapOf(
                            1 to "পরম করুণাময় ও অসীম দয়ালু আল্লাহর নামে",
                            2 to "সকল প্রশংসা জগতসমূহের প্রতিপালক আল্লাহর জন্য",
                        ),
                        audioUrlByAyah = emptyMap(),
                        translatorName = "মুহিউদ্দীন খান",
                        providerName = providerName,
                        editionId = "fw:ben-muhiuddinkhan",
                    )
            }
            val repo = QuranRepository(
                context = context,
                quranDao = db.quranDao(),
                prefsRepo = prefs,
                bengaliSourceChain = BengaliMeaningSourceChain(listOf(fakeSource)),
            )
            repo.ensureSurahsSeeded()

            // Seed Arabic-only cached rows (reproducing the blank Bengali bug)
            db.quranDao().saveSurahAyahsPreservingBookmarks(
                surahNumber = 1,
                ayahs = (1..7).map { n ->
                    QuranAyahEntity(
                        surahNumber = 1,
                        ayahNumber = n,
                        arabicText = "آية $n",
                        bengaliText = if (n <= 2) "" else "আয়াত $n",
                        englishText = "Ayah $n",
                        juz = 1,
                        page = 1,
                    )
                },
                downloadedAt = 1_000L,
            )

            val loaded = repo.ensureSurahLoaded(surahNumber = 1, forceRefresh = false)
            assertEquals("পরম করুণাময় ও অসীম দয়ালু আল্লাহর নামে", loaded.first { it.ayahNumber == 1 }.bengaliText)
            assertEquals("সকল প্রশংসা জগতসমূহের প্রতিপালক আল্লাহর জন্য", loaded.first { it.ayahNumber == 2 }.bengaliText)
            assertEquals("মুহিউদ্দীন খান (fawazahmed0)", repo.getTranslatorAttribution(1))
        } finally {
            db.close()
        }
    }

    // --- PART B: BubbleLayoutManager Unit Tests ---

    @Test
    fun `BubbleLayoutManager keeps bubbles separated on same-edge collision`() {
        val sameEdge = BubbleLayoutManager.computeDualLayout(
            containerWidthPx = 400f,
            containerHeightPx = 800f,
            aiSizePx = 56f,
            playerSizePx = 52f,
            marginPx = 14f,
            gapPx = 12f,
            aiVisible = true,
            aiEdgeRight = true,
            aiYFraction = 0.72f,
            playerVisible = true,
            playerEdgeRight = true,
            playerYFraction = 0.72f,
        )
        val aiCenterY = sameEdge.ai.yPx + 28f
        val playerCenterY = sameEdge.player.yPx + 26f
        assertTrue(
            "Expected non-overlapping vertical gap, got ${abs(aiCenterY - playerCenterY)}",
            abs(aiCenterY - playerCenterY) >= 28f + 26f + 12f - 0.5f,
        )

        val oppositeEdges = BubbleLayoutManager.computeDualLayout(
            containerWidthPx = 400f,
            containerHeightPx = 800f,
            aiSizePx = 56f,
            playerSizePx = 52f,
            marginPx = 14f,
            gapPx = 12f,
            aiVisible = true,
            aiEdgeRight = true,
            aiYFraction = 0.72f,
            playerVisible = true,
            playerEdgeRight = false,
            playerYFraction = 0.72f,
        )
        assertTrue(oppositeEdges.ai.xPx > oppositeEdges.player.xPx + 200f)
    }

    @Test
    fun `BubbleLayoutManager detects dismiss target and downward fling`() {
        assertTrue(
            BubbleLayoutManager.isInsideDismissTarget(
                bubbleCenterX = 200f,
                bubbleCenterY = 740f,
                targetCenterX = 200f,
                targetCenterY = 748f,
                hitRadiusPx = 50f,
            ),
        )
        assertFalse(
            BubbleLayoutManager.isInsideDismissTarget(
                bubbleCenterX = 200f,
                bubbleCenterY = 500f,
                targetCenterX = 200f,
                targetCenterY = 748f,
                hitRadiusPx = 50f,
            ),
        )
        assertTrue(BubbleLayoutManager.shouldFlingDismiss(totalDragDownPx = 180f, dismissThresholdPx = 140f))
        assertFalse(BubbleLayoutManager.shouldFlingDismiss(totalDragDownPx = 60f, dismissThresholdPx = 140f))
    }

    // --- PART B: Floating Bubble Player Compose UI Tests ---

    @Test
    fun `tapping floating bubble toggles play pause`() {
        var toggleCalls = 0
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                FloatingPlayerBubbleOverlay(
                    playbackState = DuaPlaybackState(
                        status = PlaybackStatus.PLAYING,
                        isQuranMode = true,
                        quranSurahNumber = 1,
                        quranAyahNumber = 3,
                        quranAyahCount = 7,
                        quranSurahNameBn = "সূরা আল-ফাতিহা",
                    ),
                    initialEdgeRight = false,
                    initialYFraction = 0.72f,
                    aiBubbleVisible = false,
                    aiEdgeRight = true,
                    aiYFraction = 0.72f,
                    onTogglePlayPause = { toggleCalls++ },
                    onPrevious = {},
                    onNext = {},
                    onOpenSettings = {},
                    onRetry = {},
                    onStop = {},
                    onPositionCommitted = { _, _ -> },
                )
            }
        }

        composeTestRule.onNodeWithTag("floating_player_bubble").performClick()
        assertEquals(1, toggleCalls)
    }

    @Test
    fun `expanding floating bubble shows pill and gear opens PlayerSettingsModalSheet`() {
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                var voiceSettings by remember { mutableStateOf(VoiceSettings(quranWithBengali = false)) }
                var showSheet by remember { mutableStateOf(false) }

                Box(modifier = Modifier.fillMaxSize()) {
                    FloatingPlayerBubbleOverlay(
                        playbackState = DuaPlaybackState(
                            status = PlaybackStatus.PLAYING,
                            isQuranMode = true,
                            quranSurahNumber = 1,
                            quranAyahNumber = 7,
                            quranAyahCount = 7,
                            quranSurahNameBn = "আল-ফাতিহা",
                            quranWithBengali = voiceSettings.quranWithBengali,
                        ),
                        initialEdgeRight = false,
                        initialYFraction = 0.50f,
                        aiBubbleVisible = false,
                        aiEdgeRight = true,
                        aiYFraction = 0.50f,
                        onTogglePlayPause = {},
                        onPrevious = {},
                        onNext = {},
                        onOpenSettings = { showSheet = true },
                        onRetry = {},
                        onStop = {},
                        onPositionCommitted = { _, _ -> },
                        autoCollapseDelayMs = 60_000L,
                    )

                    if (showSheet) {
                        PlayerSettingsModalSheet(
                            voiceSettings = voiceSettings,
                            sleepTimerOptionKey = "OFF",
                            sleepTimerRemainingMs = 0L,
                            sleepTimerSurahsRemaining = 0,
                            onUpdateVoiceSettings = { updated, _ -> voiceSettings = updated },
                            onOpenSleepTimer = {},
                            onDismiss = { showSheet = false },
                        )
                    }
                }
            }
        }

        // Expand pill via affordance button
        composeTestRule.onNodeWithTag("player_bubble_expand_button").performClick()
        composeTestRule.onNodeWithTag("player_bubble_expanded_pill").assertIsDisplayed()
        composeTestRule.onNodeWithText("আল-ফাতিহা • আয়াত ৭/৭").assertIsDisplayed()

        // Tap gear -> opens PlayerSettingsModalSheet
        composeTestRule.onNodeWithTag("player_pill_settings_button").performClick()
        composeTestRule.onNodeWithTag("player_settings_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("sheet_switch_quran_with_bengali").performClick()
    }

    @Test
    fun `AI dot renders ONLY when AI_TTS is active and stays hidden for REAL voice`() {
        var isAiTts by mutableStateOf(false)
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                FloatingPlayerBubbleOverlay(
                    playbackState = DuaPlaybackState(
                        status = PlaybackStatus.PLAYING,
                        isQuranMode = true,
                        quranSurahNumber = 1,
                        quranAyahNumber = 1,
                        quranAyahCount = 7,
                        quranWithBengali = true,
                        quranPhase = AyahPlaybackPhase.BENGALI,
                        quranBengaliAudioType = if (isAiTts) DuaAudioType.AI_TTS else DuaAudioType.REAL,
                        quranBengaliVoiceKind = if (isAiTts) {
                            com.example.audio.BengaliVoiceKind.CLOUD_TTS
                        } else {
                            com.example.audio.BengaliVoiceKind.REAL
                        },
                    ),
                    initialEdgeRight = false,
                    initialYFraction = 0.6f,
                    aiBubbleVisible = false,
                    aiEdgeRight = true,
                    aiYFraction = 0.6f,
                    onTogglePlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onOpenSettings = {},
                    onRetry = {},
                    onStop = {},
                    onPositionCommitted = { _, _ -> },
                )
            }
        }

        composeTestRule.onNodeWithTag("player_bubble_ai_dot").assertDoesNotExist()
        isAiTts = true
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("player_bubble_ai_dot").assertIsDisplayed()
    }

    @Test
    fun `dragging floating bubble snaps to nearest horizontal edge and persists position`() {
        var committedEdgeRight: Boolean? = null
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                FloatingPlayerBubbleOverlay(
                    playbackState = DuaPlaybackState(
                        status = PlaybackStatus.PLAYING,
                        isQuranMode = true,
                        quranSurahNumber = 1,
                        quranAyahNumber = 1,
                        quranAyahCount = 7,
                    ),
                    initialEdgeRight = false,
                    initialYFraction = 0.50f,
                    aiBubbleVisible = false,
                    aiEdgeRight = true,
                    aiYFraction = 0.50f,
                    onTogglePlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onOpenSettings = {},
                    onRetry = {},
                    onStop = {},
                    onPositionCommitted = { right, _ -> committedEdgeRight = right },
                )
            }
        }

        composeTestRule.onNodeWithTag("floating_player_bubble").performTouchInput {
            swipe(
                start = Offset(centerX, centerY),
                end = Offset(centerX + 380f, centerY),
                durationMillis = 200,
            )
        }
        composeTestRule.waitForIdle()
        assertEquals(true, committedEdgeRight)
    }

    @Test
    fun `swiping floating bubble downward stops audio`() {
        var stopCalls = 0
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                FloatingPlayerBubbleOverlay(
                    playbackState = DuaPlaybackState(
                        status = PlaybackStatus.PLAYING,
                        isQuranMode = true,
                        quranSurahNumber = 1,
                        quranAyahNumber = 2,
                        quranAyahCount = 7,
                    ),
                    initialEdgeRight = false,
                    initialYFraction = 0.40f,
                    aiBubbleVisible = false,
                    aiEdgeRight = true,
                    aiYFraction = 0.40f,
                    onTogglePlayPause = {},
                    onPrevious = {},
                    onNext = {},
                    onOpenSettings = {},
                    onRetry = {},
                    onStop = { stopCalls++ },
                    onPositionCommitted = { _, _ -> },
                )
            }
        }

        composeTestRule.onNodeWithTag("floating_player_bubble").performTouchInput {
            swipe(
                start = Offset(centerX, centerY),
                end = Offset(centerX, centerY + 420f),
                durationMillis = 180,
            )
        }
        composeTestRule.waitForIdle()
        assertEquals(1, stopCalls)
    }

    @Test
    fun `FloatingAiBubbleOverlay and FloatingPlayerBubbleOverlay do not overlap`() {
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    FloatingAiBubbleOverlay(
                        visible = true,
                        initialEdgeRight = true,
                        initialYFraction = 0.72f,
                        hasNewSuggestion = false,
                        onTap = {},
                        onHideUntilNextLaunch = {},
                        onPositionCommitted = { _, _ -> },
                    )
                    FloatingPlayerBubbleOverlay(
                        playbackState = DuaPlaybackState(
                            status = PlaybackStatus.PLAYING,
                            isQuranMode = true,
                            quranSurahNumber = 1,
                            quranAyahNumber = 1,
                            quranAyahCount = 7,
                        ),
                        initialEdgeRight = true,
                        initialYFraction = 0.72f,
                        aiBubbleVisible = true,
                        aiEdgeRight = true,
                        aiYFraction = 0.72f,
                        onTogglePlayPause = {},
                        onPrevious = {},
                        onNext = {},
                        onOpenSettings = {},
                        onRetry = {},
                        onStop = {},
                        onPositionCommitted = { _, _ -> },
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        val aiBounds = composeTestRule.onNodeWithTag("floating_ai_bubble").getUnclippedBoundsInRoot()
        val playerBounds = composeTestRule.onNodeWithTag("floating_player_bubble").getUnclippedBoundsInRoot()
        val horizontallyDisjoint = aiBounds.right <= playerBounds.left || playerBounds.right <= aiBounds.left
        val verticallyDisjoint = aiBounds.bottom <= playerBounds.top || playerBounds.bottom <= aiBounds.top
        assertTrue(
            "Bubbles overlapped: AI=$aiBounds Player=$playerBounds",
            horizontallyDisjoint || verticallyDisjoint,
        )
    }
}
