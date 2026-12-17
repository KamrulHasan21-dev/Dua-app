package com.example

import com.example.data.local.db.FeedbackActionType
import com.example.data.local.db.FeedbackEntity
import com.example.data.local.db.PreferenceProfileEntity
import com.example.data.local.db.RecommendationHistoryEntity
import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.RecommendationContext
import com.example.domain.recommendation.BackgroundIntervalEngine
import com.example.domain.recommendation.RecommendationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.random.Random

class RecommendationEngineTest {

    private val engine = RecommendationEngine()
    private val duas = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS

    @Test
    fun `bedtime routine context selects sleeping dua`() {
        val ctx = RecommendationContext(
            hourOfDay = 23,
            dayOfWeek = Calendar.MONDAY,
            dayOfMonth = 10,
            timeSlot = ContextTimeSlot.NIGHT,
            routineNote = "ঘুমানোর আগে বিশ্রাম নিচ্ছি",
            focusKeywords = "sleep",
            preferredSleepHour = 22,
            preferredWakeHour = 5,
        )
        val result = engine.recommend(
            verifiedDuas = duas,
            context = ctx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED,
            manualCategory = "Morning",
            personalizationEnabled = true,
        )
        assertNotNull(result)
        assertEquals("bukhari_6324_sleep", result!!.dua.id)
    }

    @Test
    fun `explicit travel context overrides time alone`() {
        val ctx = RecommendationContext(
            hourOfDay = 21,
            dayOfWeek = Calendar.TUESDAY,
            dayOfMonth = 11,
            timeSlot = ContextTimeSlot.NIGHT,
            routineNote = "রাতের ভ্রমণ শুরু করছি",
            focusKeywords = "travel,commute",
            preferredSleepHour = 23,
            preferredWakeHour = 5,
        )
        val result = engine.recommend(
            verifiedDuas = duas,
            context = ctx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED,
            manualCategory = "Morning",
            personalizationEnabled = true,
        )
        assertNotNull(result)
        assertEquals("abidawud_5095_leaving_home", result!!.dua.id)
    }

    @Test
    fun `repetition suppression avoids recently shown and disliked duas`() {
        val ctx = RecommendationContext(
            hourOfDay = 8,
            dayOfWeek = Calendar.WEDNESDAY,
            dayOfMonth = 12,
            timeSlot = ContextTimeSlot.MORNING,
            routineNote = "",
            focusKeywords = "",
            preferredSleepHour = 22,
            preferredWakeHour = 5,
        )
        val result = engine.recommend(
            verifiedDuas = duas,
            context = ctx,
            preferences = listOf(PreferenceProfileEntity(category = "Work & Knowledge", score = 2.0, likeCount = 5)),
            recentHistory = listOf(
                RecommendationHistoryEntity(duaId = "bukhari_6312_waking", timeSlot = "MORNING", source = "LOCAL", reason = ""),
            ),
            recentFeedback = listOf(
                FeedbackEntity(duaId = "bukhari_6312_waking", actionType = FeedbackActionType.DISLIKE, timeSlot = "MORNING"),
            ),
            backgroundMode = BackgroundUpdateMode.AI_RECOMMENDED,
            manualCategory = "Morning",
            personalizationEnabled = true,
            excludeDuaId = "bukhari_6312_waking",
        )
        assertNotNull(result)
        assertNotEquals("bukhari_6312_waking", result!!.dua.id)
        assertEquals("ibnmajah_925_knowledge", result.dua.id)
    }

    @Test
    fun `category based mode filters to chosen category`() {
        val ctx = RecommendationContext(
            hourOfDay = 14,
            dayOfWeek = Calendar.THURSDAY,
            dayOfMonth = 13,
            timeSlot = ContextTimeSlot.AFTERNOON,
            routineNote = "",
            focusKeywords = "",
            preferredSleepHour = 22,
            preferredWakeHour = 5,
        )
        val result = engine.recommend(
            verifiedDuas = duas,
            context = ctx,
            preferences = emptyList(),
            recentHistory = emptyList(),
            recentFeedback = emptyList(),
            backgroundMode = BackgroundUpdateMode.CATEGORY_BASED,
            manualCategory = "Quranic Duas",
            personalizationEnabled = true,
        )
        assertNotNull(result)
        assertEquals("Quranic Duas", result!!.dua.category)
    }

    @Test
    fun `background interval engine respects workmanager minimum of 15 minutes`() {
        val delay = BackgroundIntervalEngine.computeNextDelayMinutes(
            preferredBaseMinutes = 5,
            timeSlot = ContextTimeSlot.MORNING,
            isRandomMode = true,
            random = Random(42),
        )
        assertTrue(delay >= BackgroundIntervalEngine.MIN_WORKMANAGER_INTERVAL_MINUTES)
        assertTrue(delay <= BackgroundIntervalEngine.MAX_INTERVAL_MINUTES)
    }
}
