package com.example

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.AppUsageEventEntity
import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaVerificationStatus
import com.example.data.local.db.DynamicBgType
import com.example.data.local.db.UsageEventType
import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.local.prefs.AppBehaviorConfig
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.PersonalContextConfig
import com.example.data.local.prefs.WidgetConfig
import com.example.data.repository.BuiltInBackgroundCatalog
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.RecommendationContext
import com.example.domain.recommendation.BackgroundSelectorEngine
import com.example.domain.recommendation.BedtimeProtectionEngine
import com.example.domain.recommendation.RecommendationEngine
import com.example.widget.ResponsiveWidgetTier
import com.example.widget.WidgetLayoutSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Calendar
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoreFeaturesUnitTest {

    @Test
    fun `widget layout spec preserves all independent languages, keeps actions visible, and scales long duas`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cfg = WidgetConfig(
            showArabic = true,
            showBengaliMeaning = true,
            showBengaliPronunciation = true,
            showEnglishTranslation = true,
            arabicTextSizeSp = 24f,
            textSizeSp = 15f,
        )

        val compact = WidgetLayoutSpec.fromSize(context, DpSize(120.dp, 100.dp), cfg)
        assertEquals(ResponsiveWidgetTier.COMPACT, compact.tier)
        assertTrue(compact.arabicFontSizeSp <= 17f)
        assertTrue("Selected Arabic never hidden in compact", compact.showArabic)
        assertTrue("Selected Bengali meaning never hidden in compact", compact.showBengaliMeaning)
        assertTrue("Selected pronunciation never hidden in compact", compact.showPronunciation)
        assertTrue("Selected English never hidden in compact", compact.showEnglish)
        assertTrue("Bottom action bar visible in compact", compact.showBottomActions)
        assertTrue("Like/Dislike remain visible in compact", compact.showLikeDislikeControls)

        val veryShort = WidgetLayoutSpec.fromSize(context, DpSize(95.dp, 75.dp), cfg)
        assertTrue("Like/Dislike remain visible even in minimal height", veryShort.showBottomActions)
        assertTrue("Like/Dislike not hidden by height thresholds", veryShort.showLikeDislikeControls)

        val customSubset = cfg.copy(
            showArabic = false,
            showBengaliMeaning = true,
            showBengaliPronunciation = false,
            showEnglishTranslation = true,
        )
        val subsetSpec = WidgetLayoutSpec.fromSize(context, DpSize(120.dp, 100.dp), customSubset)
        assertFalse(subsetSpec.showArabic)
        assertTrue(subsetSpec.showBengaliMeaning)
        assertFalse(subsetSpec.showPronunciation)
        assertTrue(subsetSpec.showEnglish)

        val medium = WidgetLayoutSpec.fromSize(context, DpSize(240.dp, 130.dp), cfg)
        assertEquals(ResponsiveWidgetTier.MEDIUM, medium.tier)
        assertTrue(medium.showLikeDislikeControls)
        assertFalse(medium.showSourceReference)

        val expanded = WidgetLayoutSpec.fromSize(context, DpSize(310.dp, 260.dp), cfg)
        assertEquals(ResponsiveWidgetTier.EXPANDED, expanded.tier)
        assertEquals(24f, expanded.arabicFontSizeSp, 0.01f)
        assertTrue(expanded.showPronunciation)
        assertTrue(expanded.showEnglish)
        assertTrue(expanded.showSourceReference)
        assertTrue("Expanded fits without overflowing", expanded.fittedContentHeightPx <= expanded.availableContentHeightPx)

        val longDua = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first().copy(
            arabicText = "اَللّٰهُمَّ أَنْتَ رَبِّيْ لَا إِلٰهَ إِلَّا أَنْتَ خَلَقْتَنِيْ وَأَنَا عَبْدُكَ وَأَنَا عَلَى عَهْدِكَ وَوَعْدِكَ مَا اسْتَطَعْتُ أَعُوْذُ بِكَ مِنْ شَرِّ مَا صَنَعْتُ أَبُوْءُ لَكَ بِنِعْمَتِكَ عَلَيَّ وَأَبُوْءُ بِذَنْبِيْ فَاغْفِرْ لِيْ فَإِنَّهُ لَا يَغْفِرُ الذُّنُوْبَ إِلَّا أَنْتَ",
            bengaliMeaning = "হে আল্লাহ! আপনি আমার প্রতিপালক, আপনি ছাড়া কোনো সত্য উপাস্য নেই। আপনি আমাকে সৃষ্টি করেছেন এবং আমি আপনার বান্দা। আমি আমার সাধ্যমতো আপনার অঙ্গীকার ও প্রতিশ্রুতির ওপর রয়েছি। আমি আমার কৃতকর্মের অনিষ্ট থেকে আপনার কাছে আশ্রয় প্রার্থনা করছি।",
            englishTranslation = "O Allah, You are my Lord, none has the right to be worshipped except You. You created me and I am Your servant, and I abide to Your covenant and promise as best I can.",
        )
        val longMedium = WidgetLayoutSpec.fromSize(context, DpSize(240.dp, 130.dp), cfg, longDua)
        assertTrue("Long dua reduces Arabic font size to fit cleanly", longMedium.arabicFontSizeSp < medium.arabicFontSizeSp)
        assertTrue("Long dua marks overflow when full text exceeds widget bounds", longMedium.isContentOverflowing)
        assertTrue(longMedium.arabicMaxLines >= 1)
        assertTrue(longMedium.bengaliMaxLines >= 1)
        assertTrue(longMedium.pronunciationMaxLines >= 1)
        assertTrue(longMedium.englishMaxLines >= 1)
    }

    @Test
    fun `bedtime protection handles overnight wrap-around, learned absence, and user override`() {
        val engine = BedtimeProtectionEngine()
        val duas = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS
        val nightCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 30)
        }

        // Without custom schedule, routine hints, or learned night feedback, no fixed bedtime is forced
        val unconfiguredStatus = engine.evaluate(
            behavior = AppBehaviorConfig(bedtimeProtectionEnabled = true, bedtimeHasCustomSchedule = false),
            personalContext = PersonalContextConfig(hasUserConfiguredSleepSchedule = false),
            verifiedDuas = duas,
            recentFeedback = emptyList(),
            calendar = nightCal,
        )
        assertFalse(unconfiguredStatus.hasLearnedOrConfiguredSchedule)
        assertFalse(unconfiguredStatus.isBedtimeWindow)
        assertFalse(unconfiguredStatus.isProtectionActive)

        val behavior = AppBehaviorConfig(
            bedtimeProtectionEnabled = true,
            bedtimeStartHour = 22,
            bedtimeStartMinute = 0,
            bedtimeEndHour = 5,
            bedtimeEndMinute = 0,
            bedtimeOverrideActive = false,
            bedtimeDuaId = "bukhari_6324_sleep",
            bedtimeHasCustomSchedule = true,
        )
        val personal = PersonalContextConfig(preferredSleepHour = 22, preferredWakeHour = 5, hasUserConfiguredSleepSchedule = true)

        val activeStatus = engine.evaluate(behavior, personal, duas, calendar = nightCal)
        assertTrue(activeStatus.isBedtimeWindow)
        assertTrue(activeStatus.isProtectionActive)
        assertEquals("bukhari_6324_sleep", activeStatus.sleepingDua?.id)

        val earlyMorningCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 3)
            set(Calendar.MINUTE, 15)
        }
        assertTrue(engine.evaluate(behavior, personal, duas, calendar = earlyMorningCal).isProtectionActive)

        val afternoonCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 14)
            set(Calendar.MINUTE, 0)
        }
        assertFalse(engine.evaluate(behavior, personal, duas, calendar = afternoonCal).isProtectionActive)

        val overridden = engine.evaluate(behavior.copy(bedtimeOverrideActive = true), personal, duas, calendar = nightCal)
        assertTrue(overridden.isBedtimeWindow)
        assertFalse(overridden.isProtectionActive)
    }

    @Test
    fun `recommendation engine excludes unverified entries and uses recent usage events`() {
        val engine = RecommendationEngine()
        val unverified = DuaEntity(
            id = "unverified_user_entry",
            titleBn = "ব্যক্তিগত নোট",
            titleEn = "Personal Note",
            arabicText = "اللهم بارك",
            bengaliPronunciation = "",
            bengaliMeaning = "হে আল্লাহ বরকত দিন",
            englishTranslation = "",
            sourceReference = "User note",
            category = "Morning",
            contextTags = "morning,study",
            isVerified = false,
            verificationNote = "Unverified",
            verificationStatus = DuaVerificationStatus.UNVERIFIED,
            sourceType = DuaSourceType.USER_ADDED,
        )
        val pool = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS + unverified
        val ctx = RecommendationContext(
            hourOfDay = 9,
            dayOfWeek = Calendar.MONDAY,
            dayOfMonth = 15,
            timeSlot = ContextTimeSlot.MORNING,
            routineNote = "",
            focusKeywords = "",
            preferredSleepHour = 22,
            preferredWakeHour = 5,
        )
        val usage = listOf(
            AppUsageEventEntity(eventType = UsageEventType.VIEW_DUA_DETAIL, category = "Quranic Duas"),
            AppUsageEventEntity(eventType = UsageEventType.FILTER_CATEGORY, category = "Quranic Duas"),
            AppUsageEventEntity(eventType = UsageEventType.VIEW_DUA_DETAIL, category = "Quranic Duas"),
        )

        val rec = engine.recommend(
            verifiedDuas = pool,
            context = ctx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED,
            manualCategory = "Morning",
            personalizationEnabled = true,
            recentUsageEvents = usage,
        )
        assertNotNull(rec)
        assertTrue(rec!!.dua.isEffectivelyVerified)
        assertNotEquals("unverified_user_entry", rec.dua.id)

        // Randomization excludes active dua id when alternatives exist
        val randomRec = engine.recommend(
            verifiedDuas = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS,
            context = ctx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.RANDOM,
            manualCategory = "Morning",
            personalizationEnabled = true,
            excludeDuaId = rec.dua.id,
            random = Random(7),
        )
        assertNotNull(randomRec)
        assertNotEquals(rec.dua.id, randomRec!!.dua.id)
    }

    @Test
    fun `background selector honors manual lock, category match, AI tags, and random exclusion`() {
        val selector = BackgroundSelectorEngine()
        val catalog = BuiltInBackgroundCatalog.INITIAL_BACKGROUNDS
        val sleepDua = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first { it.id == "bukhari_6324_sleep" }

        // 1. AI / Context matching selects night/sleep background
        val aiPick = selector.selectBackground(
            catalog = catalog,
            dua = sleepDua,
            timeSlot = ContextTimeSlot.NIGHT,
            mode = BackgroundUpdateMode.AI_RECOMMENDED,
            random = Random(1),
        )
        assertNotNull(aiPick)
        assertTrue(aiPick!!.categoryTags.contains("sleep") || aiPick.categoryTags.contains("night"))

        // 2. Manual lock always overrides
        val lockedCatalog = catalog.mapIndexed { idx, item ->
            if (idx == 5) item.copy(isLockedManual = true) else item
        }
        val lockedPick = selector.selectBackground(
            catalog = lockedCatalog,
            dua = sleepDua,
            timeSlot = ContextTimeSlot.NIGHT,
            mode = BackgroundUpdateMode.RANDOM,
        )
        assertEquals(lockedCatalog[5].id, lockedPick?.id)

        // 3. Random mode picks an alternative excluding current
        val randomPick = selector.selectBackground(
            catalog = catalog,
            dua = sleepDua,
            timeSlot = ContextTimeSlot.MORNING,
            mode = BackgroundUpdateMode.RANDOM,
            excludeBackgroundId = catalog.first().id,
            random = Random(3),
        )
        assertNotNull(randomPick)
        assertNotEquals(catalog.first().id, randomPick!!.id)
    }
}
