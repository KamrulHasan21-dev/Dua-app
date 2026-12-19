package com.example

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.audio.AudioStepKind
import com.example.audio.DuaAudioResolver
import com.example.audio.DuaPlaybackService
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.VoiceSettings
import com.example.data.local.prefs.WidgetConfig
import com.example.ui.components.AiBubbleGeometry
import com.example.ui.components.AiChatModalSheet
import com.example.ui.components.FloatingAiBubbleOverlay
import com.example.ui.theme.AdaptiveDuaTheme
import com.example.ui.viewmodel.AiChatUiState
import com.example.widget.WidgetLayoutSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VoiceAndAiBubbleTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleDua(
        id: String = "quran_2_201",
        audioUrl: String = "https://cdn.islamic.network/quran/audio/128/ar.alafasy/208.mp3",
        arabicText: String = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً",
        bengaliMeaning: String = "হে আমাদের রব, আমাদেরকে দুনিয়াতে কল্যাণ দান করুন।",
    ): DuaEntity = DuaEntity(
        id = id,
        titleBn = "দুনিয়া ও আখিরাতের কল্যাণ",
        titleEn = "Good in This World and the Hereafter",
        arabicText = arabicText,
        bengaliPronunciation = "রাব্বানা আতিনা ফিদ্দুনইয়া হাসানাতান",
        bengaliMeaning = bengaliMeaning,
        englishTranslation = "Our Lord, grant us good in this world.",
        sourceReference = "Quran 2:201",
        category = "Morning",
        contextTags = "quran,rabbana",
        isVerified = true,
        verificationNote = "Verified Quranic ayah",
        quranRef = "2:201",
        audioUrl = audioUrl,
    )

    @Test
    fun `audio fallback puts rewritten reciter url first, original second, and arabic tts third`() {
        val dua = sampleDua()
        val plan = DuaAudioResolver.resolvePlaybackPlan(
            dua = dua,
            reciterId = "ar.husary",
            readBengaliMeaning = false,
            bengaliTtsAvailable = true,
        )

        assertEquals(3, plan.arabicFallbackOrder.size)
        assertEquals(AudioStepKind.REMOTE_URL, plan.arabicFallbackOrder[0].kind)
        assertEquals(
            "https://cdn.islamic.network/quran/audio/128/ar.husary/208.mp3",
            plan.arabicFallbackOrder[0].url,
        )
        assertFalse(plan.arabicFallbackOrder[0].isFallback)

        assertEquals(AudioStepKind.REMOTE_URL, plan.arabicFallbackOrder[1].kind)
        assertEquals(dua.audioUrl, plan.arabicFallbackOrder[1].url)
        assertTrue(plan.arabicFallbackOrder[1].isFallback)

        assertEquals(AudioStepKind.ARABIC_TTS, plan.arabicFallbackOrder[2].kind)
        assertEquals("ar", plan.arabicFallbackOrder[2].languageTag)
        assertTrue(plan.arabicFallbackOrder[2].isFallback)

        val second = DuaAudioResolver.nextFallbackAfter(plan, 0)
        assertEquals(1, second?.first)
        assertEquals(dua.audioUrl, second?.second?.url)

        val third = DuaAudioResolver.nextFallbackAfter(plan, 1)
        assertEquals(2, third?.first)
        assertEquals(AudioStepKind.ARABIC_TTS, third?.second?.kind)

        assertNull(DuaAudioResolver.nextFallbackAfter(plan, 2))
    }

    @Test
    fun `audio fallback with default reciter uses original url then arabic tts`() {
        val dua = sampleDua()
        val plan = DuaAudioResolver.resolvePlaybackPlan(
            dua = dua,
            reciterId = ReciterOption.DEFAULT_EDITION_ID,
            readBengaliMeaning = false,
        )

        assertEquals(2, plan.arabicFallbackOrder.size)
        assertEquals(AudioStepKind.REMOTE_URL, plan.arabicFallbackOrder[0].kind)
        assertEquals(dua.audioUrl, plan.arabicFallbackOrder[0].url)
        assertEquals(AudioStepKind.ARABIC_TTS, plan.arabicFallbackOrder[1].kind)
    }

    @Test
    fun `audio fallback skips blank or invalid urls and starts directly with arabic tts`() {
        val blankPlan = DuaAudioResolver.resolvePlaybackPlan(sampleDua(audioUrl = "   "))
        assertEquals(1, blankPlan.arabicFallbackOrder.size)
        assertEquals(AudioStepKind.ARABIC_TTS, blankPlan.arabicFallbackOrder[0].kind)
        assertFalse(blankPlan.arabicFallbackOrder[0].isFallback)

        val invalidPlan = DuaAudioResolver.resolvePlaybackPlan(sampleDua(audioUrl = "ftp://example.com/a.mp3"))
        assertEquals(1, invalidPlan.arabicFallbackOrder.size)
        assertEquals(AudioStepKind.ARABIC_TTS, invalidPlan.arabicFallbackOrder[0].kind)
    }

    @Test
    fun `audio resolver upgrades http urls to https`() {
        val upgraded = DuaAudioResolver.normalizeAudioUrl("http://cdn.islamic.network/quran/audio/128/ar.alafasy/208.mp3")
        assertEquals("https://cdn.islamic.network/quran/audio/128/ar.alafasy/208.mp3", upgraded)
    }

    @Test
    fun `bengali meaning tts checks bn-BD availability and flags missing voice hint`() {
        val dua = sampleDua()
        val availablePlan = DuaAudioResolver.resolvePlaybackPlan(
            dua = dua,
            readBengaliMeaning = true,
            bengaliTtsAvailable = true,
        )
        assertNotNull(availablePlan.meaningStep)
        assertEquals(AudioStepKind.BENGALI_MEANING_TTS, availablePlan.meaningStep?.kind)
        assertEquals("bn-BD", availablePlan.meaningStep?.languageTag)
        assertFalse(availablePlan.missingBengaliTtsHint)

        val missingPlan = DuaAudioResolver.resolvePlaybackPlan(
            dua = dua,
            readBengaliMeaning = true,
            bengaliTtsAvailable = false,
        )
        assertNull(missingPlan.meaningStep)
        assertTrue(missingPlan.missingBengaliTtsHint)
    }

    @Test
    fun `voice settings defaults keep autoPlay off and sanitize speed and repeat`() {
        val defaults = VoiceSettings()
        assertFalse(defaults.autoPlay)
        assertFalse(defaults.readBengaliMeaning)
        assertEquals(ReciterOption.DEFAULT_EDITION_ID, defaults.reciterId)
        assertEquals(1.0f, defaults.playbackSpeed, 0.001f)
        assertEquals(1, defaults.repeatCount)
        assertEquals(0.75f, VoiceSettings.sanitizeSpeed(0.6f), 0.001f)
        assertEquals(1.25f, VoiceSettings.sanitizeSpeed(2.0f), 0.001f)
        assertEquals(1, VoiceSettings.sanitizeRepeat(5))
        assertEquals(7, VoiceSettings.sanitizeRepeat(7))
    }

    @Test
    fun `widget layout hides audio button on 2x2 and short sizes and shows on medium and expanded`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val config = WidgetConfig()
        val dua = sampleDua()

        val compact = WidgetLayoutSpec.fromSize(context, DpSize(150.dp, 120.dp), config, dua)
        val squareSmall = WidgetLayoutSpec.fromSize(context, DpSize(180.dp, 180.dp), config, dua)
        val shortWide = WidgetLayoutSpec.fromSize(context, DpSize(260.dp, 115.dp), config, dua)
        val tightMedium = WidgetLayoutSpec.fromSize(context, DpSize(280.dp, 160.dp), config, dua)
        val mediumWithSpace = WidgetLayoutSpec.fromSize(
            context,
            DpSize(280.dp, 190.dp),
            config.copy(showBengaliPronunciation = false),
            dua,
        )
        val expanded = WidgetLayoutSpec.fromSize(context, DpSize(310.dp, 260.dp), config, dua)

        assertFalse(compact.showAudioButton)
        assertFalse(squareSmall.showAudioButton)
        assertFalse(shortWide.showAudioButton)
        if (tightMedium.availableContentHeightDp < 44f) {
            assertFalse(tightMedium.showAudioButton)
        } else {
            assertTrue(tightMedium.showAudioButton)
        }
        assertTrue(mediumWithSpace.showAudioButton)
        assertTrue(expanded.showAudioButton)
    }

    @Test
    fun `manifest has mediaPlayback foreground service permission and no overlay permission`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pm = context.packageManager
        val pkgInfo = pm.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES,
        )
        val permissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
        assertFalse(
            "SYSTEM_ALERT_WINDOW must never be declared",
            permissions.contains(Manifest.permission.SYSTEM_ALERT_WINDOW),
        )
        assertTrue(permissions.contains(Manifest.permission.FOREGROUND_SERVICE))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            assertTrue(permissions.contains(Manifest.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK))
        }

        val serviceInfo = pm.getServiceInfo(
            ComponentName(context, DuaPlaybackService::class.java),
            0,
        )
        assertEquals(
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
            serviceInfo.foregroundServiceType and ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    @Test
    fun `bubble geometry snaps to nearest horizontal edge and clamps y fraction`() {
        assertFalse(AiBubbleGeometry.snapToRightEdge(bubbleCenterX = 120f, containerWidthPx = 400f))
        assertTrue(AiBubbleGeometry.snapToRightEdge(bubbleCenterX = 200f, containerWidthPx = 400f))
        assertTrue(AiBubbleGeometry.snapToRightEdge(bubbleCenterX = 360f, containerWidthPx = 400f))
        assertTrue(AiBubbleGeometry.snapToRightEdge(bubbleCenterX = 10f, containerWidthPx = 0f))

        assertEquals(0.04f, AiBubbleGeometry.clampYFraction(-50f, 500f), 0.001f)
        assertEquals(0.5f, AiBubbleGeometry.clampYFraction(250f, 500f), 0.001f)
        assertEquals(0.96f, AiBubbleGeometry.clampYFraction(900f, 500f), 0.001f)
    }

    @Test
    fun `floating ai bubble drags and snaps to edges and long press offers hide`() {
        var committedEdgeRight: Boolean? = null
        var committedY: Float? = null
        var hiddenCalled = false

        composeTestRule.setContent {
            AdaptiveDuaTheme {
                Box(modifier = Modifier.size(width = 360.dp, height = 640.dp)) {
                    FloatingAiBubbleOverlay(
                        visible = true,
                        initialEdgeRight = true,
                        initialYFraction = 0.6f,
                        hasNewSuggestion = true,
                        onTap = {},
                        onHideUntilNextLaunch = { hiddenCalled = true },
                        onPositionCommitted = { edgeRight, yFrac ->
                            committedEdgeRight = edgeRight
                            committedY = yFrac
                        },
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("floating_ai_bubble").assertIsDisplayed()
        composeTestRule.onNodeWithTag("floating_ai_bubble_dot").assertIsDisplayed()

        // Drag from right side across center to left side -> snaps left
        composeTestRule.onNodeWithTag("floating_ai_bubble").performTouchInput {
            swipe(
                start = center,
                end = Offset(center.x - 280f, center.y - 40f),
                durationMillis = 250,
            )
        }
        composeTestRule.waitForIdle()
        assertEquals(false, committedEdgeRight)
        assertNotNull(committedY)

        // Drag from left side back across center to right side -> snaps right
        composeTestRule.onNodeWithTag("floating_ai_bubble").performTouchInput {
            swipe(
                start = center,
                end = Offset(center.x + 280f, center.y + 40f),
                durationMillis = 250,
            )
        }
        composeTestRule.waitForIdle()
        assertEquals(true, committedEdgeRight)

        // Long press opens "লুকান" menu item
        composeTestRule.onNodeWithTag("floating_ai_bubble").performTouchInput {
            longClick()
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("লুকান").assertIsDisplayed()
        composeTestRule.onNodeWithTag("floating_ai_bubble_hide_option").performClick()
        composeTestRule.waitForIdle()
        assertTrue(hiddenCalled)
    }

    @Test
    fun `tapping floating ai bubble opens modal chat sheet with quick chips and closes cleanly`() {
        composeTestRule.setContent {
            AdaptiveDuaTheme {
                var showSheet by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxSize()) {
                    FloatingAiBubbleOverlay(
                        visible = !showSheet,
                        initialEdgeRight = true,
                        initialYFraction = 0.72f,
                        hasNewSuggestion = false,
                        onTap = { showSheet = true },
                        onHideUntilNextLaunch = {},
                        onPositionCommitted = { _, _ -> },
                    )
                    if (showSheet) {
                        AiChatModalSheet(
                            state = AiChatUiState(isAiConfigured = true),
                            onDismiss = { showSheet = false },
                            onOpenSettings = {},
                            onSendMessage = {},
                            onUndoAction = {},
                            onAddMemory = { _, _ -> },
                            onUpdateMemory = { _, _, _ -> },
                            onDeleteMemory = {},
                            onClearAllMemories = {},
                            onClearChat = {},
                            onClearStatus = {},
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("floating_ai_bubble").assertIsDisplayed()
        composeTestRule.onNodeWithTag("floating_ai_bubble_dot").assertDoesNotExist()
        composeTestRule.onNodeWithTag("floating_ai_bubble").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ai_chat_modal_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("আজকের দোয়া সুপারিশ").assertIsDisplayed()
        composeTestRule.onNodeWithText("ঘুমের দোয়া").assertIsDisplayed()
        composeTestRule.onNodeWithText("রিফ্রেশ ৩০ মিনিট").assertIsDisplayed()

        composeTestRule.onNodeWithTag("ai_chat_close_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("ai_chat_modal_sheet").assertDoesNotExist()
        composeTestRule.onNodeWithTag("floating_ai_bubble").assertIsDisplayed()
    }
}
