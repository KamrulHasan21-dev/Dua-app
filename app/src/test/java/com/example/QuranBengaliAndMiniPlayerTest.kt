package com.example

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import com.example.audio.AyahPlaybackController
import com.example.audio.AyahPlaybackPhase
import com.example.audio.AyahStepCommand
import com.example.audio.DuaPlaybackState
import com.example.audio.PlaybackStatus
import com.example.data.local.db.DuaAudioType
import com.example.data.local.prefs.QuranRepeatMode
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.VoiceSettings
import com.example.data.remote.sources.QuranBengaliAudioSource
import com.example.ui.components.PlayerSettingsModalSheet
import com.example.ui.components.QuranMiniPlayer
import com.example.ui.theme.AdaptiveDuaTheme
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuranBengaliAndMiniPlayerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // --- PART A: Unit Tests ---

    @Test
    fun `voiceSettings defaults match specification`() {
        val defaults = VoiceSettings()
        assertFalse(defaults.quranWithBengali)
        assertEquals(ReciterOption.DEFAULT_EDITION_ID, defaults.quranReciter)
        assertEquals(1.0f, defaults.bengaliVoiceSpeed, 0.001f)
        assertEquals(400L, defaults.gapBetweenArabicAndBengaliMs)
        assertFalse(defaults.quranBnTtsHintSeen)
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
    fun `QuranBengaliAudioSource parses Al Quran Cloud and Quran com JSON defensively`() {
        val source = QuranBengaliAudioSource()

        val editionJson = """
            {"code":200,"status":"OK","data":[
                {"identifier":"bn.bengali","language":"bn","format":"text"},
                {"identifier":"bn.audio_sample","language":"bn","format":"audio","extra":"ignored"}
            ]}
        """.trimIndent()
        assertEquals("bn.audio_sample", source.parseAlQuranBengaliAudioEdition(editionJson))

        val surahAudioJson = """
            {"code":200,"data":{"number":1,"ayahs":[
                {"numberInSurah":1,"audio":"http://cdn.islamic.network/bn/1.mp3"},
                {"numberInSurah":2,"audio":""}
            ]}}
        """.trimIndent()
        assertEquals(
            mapOf(1 to "https://cdn.islamic.network/bn/1.mp3"),
            source.parseAlQuranSurahAudioMap(surahAudioJson),
        )

        val quranComRecitationsJson = """
            {"recitations":[
                {"id":7,"reciter_name":"Mishari Rashid al-Afasy","style":"Murattal"},
                {"id":99,"reciter_name":"Bengali Translation Audio","translated_name":{"language_name":"bengali"}}
            ]}
        """.trimIndent()
        assertEquals(99, source.parseQuranComBengaliRecitationId(quranComRecitationsJson))

        val quranComFilesJson = """
            {"audio_files":[
                {"verse_key":"1:1","url":"Alafasy/mp3/001001.mp3"},
                {"verse_key":"1:2","url":"http://audio.qurancdn.com/bn/001002.mp3"}
            ]}
        """.trimIndent()
        assertEquals(
            mapOf(
                1 to "https://verses.quran.com/Alafasy/mp3/001001.mp3",
                2 to "https://audio.qurancdn.com/bn/001002.mp3",
            ),
            source.parseQuranComAudioMap(quranComFilesJson),
        )
    }

    // --- PART B: Compose UI Tests ---

    @Test
    fun `tapping gear opens PlayerSettingsSheet and toggling Bengali updates mini-player chip`() {
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                var voiceSettings by remember { mutableStateOf(VoiceSettings(quranWithBengali = false)) }
                var showSheet by remember { mutableStateOf(false) }

                val playbackState = DuaPlaybackState(
                    status = PlaybackStatus.PLAYING,
                    isQuranMode = true,
                    quranSurahNumber = 2,
                    quranAyahNumber = 12,
                    quranAyahCount = 286,
                    quranSurahNameBn = "সূরা আল-বাকারা",
                    quranSurahNameAr = "البقرة",
                    quranWithBengali = voiceSettings.quranWithBengali,
                    quranPhase = AyahPlaybackPhase.ARABIC,
                    quranBengaliAudioType = DuaAudioType.AI_TTS,
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    QuranMiniPlayer(
                        playbackState = playbackState,
                        onOpenReader = { _, _ -> },
                        onTogglePlayPause = {},
                        onStop = {},
                        onRetry = {},
                        onOpenSleepTimer = {},
                        onOpenSettings = { showSheet = true },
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

        // Initially shows "শুধু আরবি"
        composeTestRule.onNodeWithText("শুধু আরবি").assertIsDisplayed()

        // Tap gear icon -> modal bottom sheet opens
        composeTestRule.onNodeWithTag("mini_player_settings_button").performClick()
        composeTestRule.onNodeWithTag("player_settings_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("প্লেয়ার সেটিংস").assertIsDisplayed()

        // Toggle "বাংলা অর্থসহ শুনুন"
        composeTestRule.onNodeWithTag("sheet_switch_quran_with_bengali").performClick()
        composeTestRule.onNodeWithText("বাংলা সহ").assertIsDisplayed()
    }

    @Test
    fun `swiping mini-player horizontally stops audio`() {
        var stopCalled = 0
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                QuranMiniPlayer(
                    playbackState = DuaPlaybackState(
                        status = PlaybackStatus.PLAYING,
                        isQuranMode = true,
                        quranSurahNumber = 1,
                        quranAyahNumber = 1,
                        quranAyahCount = 7,
                        quranSurahNameBn = "সূরা আল-ফাতিহা",
                        quranSurahNameAr = "الفاتحة",
                    ),
                    onOpenReader = { _, _ -> },
                    onTogglePlayPause = {},
                    onStop = { stopCalled++ },
                    onRetry = {},
                    onOpenSleepTimer = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("quran_mini_player").performTouchInput {
            swipe(
                start = Offset(centerX, centerY),
                end = Offset(centerX + 450f, centerY),
                durationMillis = 150,
            )
        }
        composeTestRule.waitForIdle()
        assertEquals(1, stopCalled)
    }

    @Test
    fun `swiping mini-player downward stops audio`() {
        var stopCalled = 0
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                QuranMiniPlayer(
                    playbackState = DuaPlaybackState(
                        status = PlaybackStatus.PLAYING,
                        isQuranMode = true,
                        quranSurahNumber = 1,
                        quranAyahNumber = 2,
                        quranAyahCount = 7,
                        quranSurahNameBn = "সূরা আল-ফাতিহা",
                        quranSurahNameAr = "الفاتحة",
                    ),
                    onOpenReader = { _, _ -> },
                    onTogglePlayPause = {},
                    onStop = { stopCalled++ },
                    onRetry = {},
                    onOpenSleepTimer = {},
                )
            }
        }

        composeTestRule.onNodeWithTag("quran_mini_player").performTouchInput {
            swipe(
                start = Offset(centerX, centerY),
                end = Offset(centerX, centerY + 450f),
                durationMillis = 150,
            )
        }
        composeTestRule.waitForIdle()
        assertEquals(1, stopCalled)
    }
}
