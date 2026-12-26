package com.example

import com.example.data.local.db.DuaEntity
import com.example.data.remote.AIProvider
import com.example.data.remote.AiApiConfig
import com.example.data.remote.AiConnectionTestResult
import com.example.data.remote.AiSelectionResponse
import com.example.data.remote.AiTimeSceneResponse
import com.example.data.remote.AiTranslationResponse
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.remote.TranslationTargetLanguage
import com.example.data.repository.TimeSceneRepository
import com.example.domain.model.ContextTimeSlot
import com.example.domain.model.RecommendationContext
import com.example.domain.model.TimeSceneActionType
import com.example.domain.model.TimeSceneSource
import com.example.domain.model.TimeSceneSuggestion
import com.example.domain.recommendation.LocalTimeSceneEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class TimeSceneTest {

    private val morningDua = DuaEntity(
        id = "dua_morning_wake",
        titleBn = "ঘুম থেকে ওঠার দোয়া",
        titleEn = "Dua upon waking up",
        arabicText = "الْحَمْدُ لِلَّهِ الَّذِي أَحْيَانَا",
        bengaliPronunciation = "আলহামদুলিল্লাহিল্লাযী আহইয়ানা",
        bengaliMeaning = "সমস্ত প্রশংসা আল্লাহর জন্য",
        englishTranslation = "Praise be to Allah who gave us life",
        sourceReference = "Sahih al-Bukhari 6324",
        category = "সকালের দোয়া",
        contextTags = "morning,waking",
        isVerified = true,
        verificationNote = "Verified",
    )

    private val afternoonDua = DuaEntity(
        id = "dua_afternoon_rizq",
        titleBn = "দুপুর ও বিকেলের প্রশান্তির দোয়া",
        titleEn = "Afternoon Dua for goodness",
        arabicText = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً",
        bengaliPronunciation = "রাব্বানা আতিনা ফিদ্দুনইয়া হাসানাহ",
        bengaliMeaning = "হে আমাদের রব, আমাদের কল্যাণ দান করুন",
        englishTranslation = "Our Lord, grant us good in this world",
        sourceReference = "Quran 2:201",
        category = "দৈনন্দিন দোয়া",
        contextTags = "afternoon,dhikr",
        isVerified = true,
        verificationNote = "Verified",
    )

    private val eveningDua = DuaEntity(
        id = "dua_evening_protect",
        titleBn = "সন্ধ্যার সুরক্ষার দোয়া",
        titleEn = "Evening protection dua",
        arabicText = "بِسْمِ اللَّهِ الَّذِي لَا يَضُرُّ",
        bengaliPronunciation = "বিসমিল্লাহিল্লাযী লা ইয়াদুররু",
        bengaliMeaning = "আল্লাহর নামে শুরু করছি",
        englishTranslation = "In the name of Allah",
        sourceReference = "Sunan Abi Dawud 5088",
        category = "সন্ধ্যার দোয়া",
        contextTags = "evening,protection",
        isVerified = true,
        verificationNote = "Verified",
    )

    private val nightDua = DuaEntity(
        id = "dua_night_sleep",
        titleBn = "ঘুমানোর আগের দোয়া",
        titleEn = "Dua before sleeping",
        arabicText = "بِاسْمِكَ اللَّهُمَّ أَمُوتُ وَأَحْيَا",
        bengaliPronunciation = "বিসমিকা আল্লাহুম্মা আমুতু ওয়া আহইয়া",
        bengaliMeaning = "হে আল্লাহ আপনার নামে মৃত্যুবরণ করি ও জীবিত হই",
        englishTranslation = "In Your name, O Allah, I die and I live",
        sourceReference = "Sahih al-Bukhari 6324",
        category = "রাতের দোয়া",
        contextTags = "night,sleep,bedtime",
        isVerified = true,
        verificationNote = "Verified",
    )

    private val allDuas = listOf(morningDua, afternoonDua, eveningDua, nightDua)

    private fun calendarAt(hour: Int, minute: Int, dayOfWeek: Int = Calendar.MONDAY): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, 2026)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 21)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.DAY_OF_WEEK, dayOfWeek)
        }

    @Test
    fun localEngine_classifiesAllFourTimeScenesAndMatchesDuas() {
        val engine = LocalTimeSceneEngine()

        val morning = engine.buildLocalScene(allDuas, calendarAt(7, 10))
        assertEquals(ContextTimeSlot.MORNING, morning.scene)
        assertEquals(TimeSceneSource.LOCAL, morning.source)
        assertTrue(morning.headlineBn.contains("জেগে ওঠার"))
        assertEquals(morningDua.id, morning.suggestions.first().duaId)

        val afternoon = engine.buildLocalScene(allDuas, calendarAt(14, 30))
        assertEquals(ContextTimeSlot.AFTERNOON, afternoon.scene)
        assertTrue(afternoon.headlineBn.contains("দোয়ার"))
        assertEquals(afternoonDua.id, afternoon.suggestions.first().duaId)

        val evening = engine.buildLocalScene(allDuas, calendarAt(18, 15))
        assertEquals(ContextTimeSlot.EVENING, evening.scene)
        assertEquals(eveningDua.id, evening.suggestions.first().duaId)

        val night = engine.buildLocalScene(allDuas, calendarAt(22, 45))
        assertEquals(ContextTimeSlot.NIGHT, night.scene)
        assertEquals(nightDua.id, night.suggestions.first().duaId)
    }

    @Test
    fun localEngine_highlightsFridayInAfternoon() {
        val engine = LocalTimeSceneEngine()
        val fridayAfternoon = engine.buildLocalScene(allDuas, calendarAt(13, 0, Calendar.FRIDAY))
        assertEquals(ContextTimeSlot.AFTERNOON, fridayAfternoon.scene)
        assertTrue(fridayAfternoon.headlineBn.contains("জুমা"))
    }

    @Test
    fun openAiProvider_parseTimeSceneContent_rejectsHallucinatedDuaIdsAndStripsLeaks() {
        val provider = OpenAiCompatibleProvider()
        val rawJson = """
            {
              "scene": "AFTERNOON",
              "headlineBn": "দুপুরের দোয়ার সময় ummah_999",
              "summaryBn": "ব্যস্ত দিনের মাঝে একটু বিরতি নিয়ে দোয়া করুন।",
              "suggestions": [
                {
                  "titleBn": "কল্যাণের দোয়া",
                  "subtitleBn": "শান্তির জন্য পড়ুন",
                  "actionType": "OPEN_DUA",
                  "duaId": "dua_afternoon_rizq",
                  "iconKey": "dua"
                },
                {
                  "titleBn": "অজানা দোয়া",
                  "subtitleBn": "ভুল আইডি পরীক্ষা",
                  "actionType": "OPEN_DUA",
                  "duaId": "hallucinated_id_123",
                  "iconKey": "dua"
                }
              ]
            }
        """.trimIndent()

        val result = provider.parseTimeSceneContent(
            rawContent = rawJson,
            validDuaIds = setOf("dua_afternoon_rizq"),
            fallbackScene = ContextTimeSlot.MORNING,
        )

        assertTrue(result is AiTimeSceneResponse.Success)
        val ok = result as AiTimeSceneResponse.Success
        assertEquals(ContextTimeSlot.AFTERNOON, ok.scene)
        assertTrue(!ok.headlineBn.contains("ummah_999"))
        assertEquals(2, ok.suggestions.size)
        assertEquals(TimeSceneActionType.OPEN_DUA, ok.suggestions[0].actionType)
        assertEquals("dua_afternoon_rizq", ok.suggestions[0].duaId)
        // Hallucinated duaId must downgrade safely to OPEN_LIBRARY with null duaId
        assertEquals(TimeSceneActionType.OPEN_LIBRARY, ok.suggestions[1].actionType)
        assertNull(ok.suggestions[1].duaId)
    }

    @Test
    fun repository_usesAiWhenAvailable_andFallsBackToLocalWhenUnavailable() = runBlocking {
        val successProvider = object : AIProvider {
            override val protocolName = "FakeSuccess"
            override suspend fun selectVerifiedDuaId(
                config: AiApiConfig,
                context: RecommendationContext,
                candidates: List<DuaEntity>,
                topPreferredCategory: String?,
                currentDuaId: String?,
            ) = AiSelectionResponse.Failed("unused")

            override suspend fun translateDua(
                config: AiApiConfig,
                dua: DuaEntity,
                targetLanguage: TranslationTargetLanguage,
            ) = AiTranslationResponse.Failure("unused")

            override suspend fun determineTimeScene(
                config: AiApiConfig,
                context: RecommendationContext,
                minuteOfHour: Int,
                candidates: List<DuaEntity>,
                userMemoryLines: List<String>,
            ) = AiTimeSceneResponse.Success(
                scene = ContextTimeSlot.MORNING,
                headlineBn = "AI সকাল — জেগে ওঠার সময়",
                summaryBn = "সকালের দোয়া দিয়ে দিন শুরু করুন।",
                suggestions = listOf(
                    TimeSceneSuggestion(
                        id = "ai_m1",
                        titleBn = "সকালের দোয়া",
                        subtitleBn = "জেগে উঠে পড়ুন",
                        actionType = TimeSceneActionType.OPEN_DUA,
                        duaId = morningDua.id,
                        iconKey = "wake",
                    ),
                ),
            )

            override suspend fun testConnection(config: AiApiConfig) =
                AiConnectionTestResult.Success("ok")
        }

        val apiConfig = AiApiConfig("openai", "https://api.openai.com/v1", "sk-test-key", "gpt-4o-mini")
        val aiRepo = TimeSceneRepository(aiProvider = successProvider)
        val aiResolved = aiRepo.resolveWithConfig(
            verifiedDuas = allDuas,
            aiEnabled = true,
            apiConfig = apiConfig,
            calendar = calendarAt(6, 45),
        )
        assertEquals(TimeSceneSource.AI, aiResolved.source)
        assertEquals(ContextTimeSlot.MORNING, aiResolved.scene)
        assertEquals("AI সকাল — জেগে ওঠার সময়", aiResolved.headlineBn)

        val failingProvider = object : AIProvider {
            override val protocolName = "FakeFail"
            override suspend fun selectVerifiedDuaId(
                config: AiApiConfig,
                context: RecommendationContext,
                candidates: List<DuaEntity>,
                topPreferredCategory: String?,
                currentDuaId: String?,
            ) = AiSelectionResponse.Failed("offline")

            override suspend fun translateDua(
                config: AiApiConfig,
                dua: DuaEntity,
                targetLanguage: TranslationTargetLanguage,
            ) = AiTranslationResponse.Failure("offline")

            override suspend fun determineTimeScene(
                config: AiApiConfig,
                context: RecommendationContext,
                minuteOfHour: Int,
                candidates: List<DuaEntity>,
                userMemoryLines: List<String>,
            ) = AiTimeSceneResponse.Failure("offline")

            override suspend fun testConnection(config: AiApiConfig) =
                AiConnectionTestResult.Failure("offline")
        }

        val fallbackRepo = TimeSceneRepository(aiProvider = failingProvider)
        val fallbackResolved = fallbackRepo.resolveWithConfig(
            verifiedDuas = allDuas,
            aiEnabled = true,
            apiConfig = apiConfig,
            calendar = calendarAt(15, 10),
            forceRefresh = true,
        )
        assertEquals(TimeSceneSource.LOCAL, fallbackResolved.source)
        assertEquals(ContextTimeSlot.AFTERNOON, fallbackResolved.scene)
        assertEquals(afternoonDua.id, fallbackResolved.recommendedDuaId)
        assertTrue(fallbackResolved.fallbackNoteBn?.contains("লোকাল সময়") == true)
    }

    @Test
    fun contextTimeSlot_nextTransitionDelayMs_targetsExactSceneBoundaries() {
        val earlyMorning = calendarAt(4, 30)
        val delayToMorning = ContextTimeSlot.nextTransitionDelayMs(earlyMorning)
        assertTrue(delayToMorning in (30L * 60_000L)..(30L * 60_000L + 10_000L))

        val midMorning = calendarAt(8, 36)
        val delayToAfternoon = ContextTimeSlot.nextTransitionDelayMs(midMorning)
        val expectedAfternoonMs = ((3L * 60L) + 24L) * 60_000L
        assertTrue(delayToAfternoon in expectedAfternoonMs..(expectedAfternoonMs + 10_000L))

        val afternoon = calendarAt(14, 0)
        val delayToEvening = ContextTimeSlot.nextTransitionDelayMs(afternoon)
        assertTrue(delayToEvening in (3L * 3600_000L)..(3L * 3600_000L + 10_000L))

        val evening = calendarAt(19, 0)
        val delayToNight = ContextTimeSlot.nextTransitionDelayMs(evening)
        assertTrue(delayToNight in (2L * 3600_000L)..(2L * 3600_000L + 10_000L))

        val lateNight = calendarAt(23, 0)
        val delayToNextMorning = ContextTimeSlot.nextTransitionDelayMs(lateNight)
        assertTrue(delayToNextMorning in (6L * 3600_000L)..(6L * 3600_000L + 10_000L))
    }

    @Test
    fun localEngine_resolveDuaForScene_picksMorningDuaAt836Am() {
        val engine = LocalTimeSceneEngine()
        val picked = engine.resolveDuaForScene(allDuas, ContextTimeSlot.fromHour(8), isFriday = false)
        assertEquals(morningDua.id, picked?.id)
    }
}
