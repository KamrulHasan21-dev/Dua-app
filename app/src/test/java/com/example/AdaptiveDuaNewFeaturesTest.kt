package com.example

import android.content.Context
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.AgentActionLogEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.UserMemoryEntity
import com.example.data.local.db.UserMemorySource
import com.example.data.local.db.UserMemoryType
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.data.local.prefs.SleepScheduleConfig
import com.example.data.local.prefs.WidgetConfig
import com.example.data.remote.AiAgentActionDto
import com.example.data.remote.AiSearchItemDto
import com.example.data.remote.AiSearchPayload
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.repository.UserMemoryScorer
import com.example.domain.agent.AgentExecutionOutcome
import com.example.domain.agent.SettingsAgentExecutor
import com.example.domain.agent.SettingsAgentGateway
import com.example.domain.recommendation.AiCatalogIndexBuilder
import com.example.domain.recommendation.SleepWindowEvaluator
import com.example.widget.ResponsiveWidgetTier
import com.example.widget.WidgetTextFitter
import com.example.worker.RotationScheduler
import com.example.worker.WidgetUpdateWorker
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AdaptiveDuaNewFeaturesTest {

    // ---------------------------------------------------------
    // Part 4: Custom Refresh Interval (RotationScheduler)
    // ---------------------------------------------------------

    @Test
    fun `rotation scheduler validates interval bounds and computes flex and gap`() {
        assertNull(RotationScheduler.validateIntervalMinutes(14))
        assertNull(RotationScheduler.validateIntervalMinutes(0))
        assertNull(RotationScheduler.validateIntervalMinutes(-5))
        assertNull(RotationScheduler.validateIntervalMinutes(1441))
        assertEquals(15, RotationScheduler.validateIntervalMinutes(15))
        assertEquals(20, RotationScheduler.validateIntervalMinutes(20))
        assertEquals(1440, RotationScheduler.validateIntervalMinutes(1440))

        // Formula: min(5, interval / 4)
        assertEquals(3L, RotationScheduler.computeFlexMinutes(15))
        assertEquals(5L, RotationScheduler.computeFlexMinutes(20))
        assertEquals(5L, RotationScheduler.computeFlexMinutes(60))
        // WorkManager clamps flex to >= 5 min
        assertEquals(5L, RotationScheduler.computeWorkManagerFlexMinutes(15))
        assertEquals(5L, RotationScheduler.computeWorkManagerFlexMinutes(120))

        // Too-soon gap = interval - 1 min
        assertEquals(14L * 60_000L, RotationScheduler.computeMinGapMs(15))
        assertEquals(19L * 60_000L, RotationScheduler.computeMinGapMs(20))
        assertEquals(59L * 60_000L, RotationScheduler.computeMinGapMs(60))

        val base = 1_700_000_000_000L
        assertEquals(base + 30L * 60_000L, RotationScheduler.computeNextRotationAt(base, 30))
    }

    // ---------------------------------------------------------
    // Part 1: Countdown Row in WidgetTextFitter
    // ---------------------------------------------------------

    @Test
    fun `widget text fitter hides countdown on compact 2x2 and reserves height on medium`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cfgOn = WidgetConfig(showCountdown = true)
        val cfgOff = WidgetConfig(showCountdown = false)

        val compactFit = WidgetTextFitter.fit(context, DpSize(130.dp, 110.dp), cfgOn, sampleDua("d1", "Morning", "morning"))
        assertEquals(ResponsiveWidgetTier.COMPACT, compactFit.spec.tier)
        assertFalse(compactFit.spec.showCountdownRow)

        val medOn = WidgetTextFitter.fit(context, DpSize(300.dp, 165.dp), cfgOn, sampleDua("d1", "Morning", "morning"))
        val medOff = WidgetTextFitter.fit(context, DpSize(300.dp, 165.dp), cfgOff, sampleDua("d1", "Morning", "morning"))
        assertTrue(medOn.spec.showCountdownRow)
        assertFalse(medOff.spec.showCountdownRow)
        assertTrue(medOn.spec.availableContentHeightPx < medOff.spec.availableContentHeightPx)
    }

    // ---------------------------------------------------------
    // Part 2: AI Search Index Builder & Strict Validation
    // ---------------------------------------------------------

    @Test
    fun `catalog index builder omits full text and prefilters over 150 items to 100`() {
        val duas = (1..180).map { i ->
            sampleDua(
                id = "dua_$i",
                titleEn = if (i == 42) "Anxiety Relief" else "Supplication $i",
                category = if (i == 42) "peace" else "general",
                arabic = "ARABIC_SECRET_FULL_TEXT_$i",
                bn = "BENGALI_FULL_MEANING_$i",
            )
        }
        val built = AiCatalogIndexBuilder.build(duas, query = "anxiety peace")
        assertEquals(AiCatalogIndexBuilder.PREFILTER_TOP_COUNT, built.size)
        assertTrue(built.first().id == "dua_42")

        val compactLine = built.first().toCompactLine()
        assertFalse(compactLine.contains("ARABIC_SECRET_FULL_TEXT_42"))
        assertFalse(compactLine.contains("BENGALI_FULL_MEANING_42"))
        assertTrue(built.first().keywords.size in 1..6)
    }

    @Test
    fun `openai provider enforces dedicated ai timeouts and validates ai search matches strictly`() {
        val client = OpenAiCompatibleProvider.defaultClient()
        assertEquals(20_000, client.connectTimeoutMillis)
        assertEquals(45_000, client.readTimeoutMillis)
        assertEquals(20_000, client.writeTimeoutMillis)
        assertEquals(60_000, client.callTimeoutMillis)

        val provider = OpenAiCompatibleProvider(client = client)
        val validIds = (1..10).map { "id_$it" }.toSet()
        val payload = AiSearchPayload(
            results = listOf(
                AiSearchItemDto(id = "invented_fake", reason = "should be dropped"),
                AiSearchItemDto(id = "id_1", reason = "one two three four five six seven eight nine ten eleven twelve thirteen fourteen"),
                AiSearchItemDto(id = "id_1", reason = "duplicate dropped"),
            ) + (2..10).map { AiSearchItemDto(id = "id_$it", reason = "valid") },
        )
        val validated = provider.validateAiSearchMatches(payload, validIds)
        assertEquals(8, validated.size)
        assertEquals("id_1", validated.first().id)
        assertTrue(validated.none { it.id == "invented_fake" })
        assertEquals(12, validated.first().reason.split(Regex("\\s+")).size)
    }

    // ---------------------------------------------------------
    // Part 3: UserMemoryScorer & Local Picker
    // ---------------------------------------------------------

    @Test
    fun `user memory scorer boosts likes and topics and excludes dislikes in rotation picker`() {
        val sleepDua = sampleDua("sleep_1", "Before Sleep", "sleep", titleBn = "ঘুমের দোয়া", tags = "sleep,night")
        val travelDua = sampleDua("travel_1", "Travel Dua", "travel", titleBn = "সফরের দোয়া", tags = "travel,journey")

        val memories = listOf(
            UserMemoryEntity("m1", UserMemoryType.DISLIKE, "সফরের travel", source = UserMemorySource.CHAT),
            UserMemoryEntity("m2", UserMemoryType.LIKE, "ঘুমের sleep", source = UserMemorySource.CHAT),
        )
        val dislikedScore = UserMemoryScorer.scoreDua(travelDua, memories)
        val likedScore = UserMemoryScorer.scoreDua(sleepDua, memories)
        assertTrue(dislikedScore.stronglyDisliked)
        assertTrue(likedScore.delta > 0.0)

        repeat(20) { seed ->
            val picked = WidgetUpdateWorker.pickNextLocalDua(
                pool = listOf(sleepDua, travelDua),
                profiles = emptyList(),
                memories = memories,
                random = Random(seed),
            )
            assertEquals("sleep_1", picked.id)
        }
    }

    // ---------------------------------------------------------
    // Part 5: SleepWindowEvaluator & SettingsAgentExecutor
    // ---------------------------------------------------------

    @Test
    fun `sleep window evaluator handles past midnight and invalid formats`() {
        assertTrue(SleepWindowEvaluator.isValidHHmm("22:30"))
        assertTrue(SleepWindowEvaluator.isValidHHmm("05:00"))
        assertFalse(SleepWindowEvaluator.isValidHHmm("24:00"))
        assertFalse(SleepWindowEvaluator.isValidHHmm("9:00"))
        assertFalse(SleepWindowEvaluator.isValidHHmm("bad"))

        // Past-midnight 22:30 -> 05:30
        assertTrue(SleepWindowEvaluator.isInsideWindow(23 * 60, "22:30", "05:30"))
        assertTrue(SleepWindowEvaluator.isInsideWindow(2 * 60, "22:30", "05:30"))
        assertFalse(SleepWindowEvaluator.isInsideWindow(12 * 60, "22:30", "05:30"))
        assertFalse(SleepWindowEvaluator.isInsideWindow(5 * 60 + 30, "22:30", "05:30"))

        // Same-day 01:00 -> 05:00
        assertTrue(SleepWindowEvaluator.isInsideWindow(2 * 60, "01:00", "05:00"))
        assertFalse(SleepWindowEvaluator.isInsideWindow(23 * 60, "01:00", "05:00"))
        // Equal start/end means disabled/empty
        assertFalse(SleepWindowEvaluator.isInsideWindow(10 * 60, "08:00", "08:00"))

        assertTrue(SleepWindowEvaluator.isSleepCategoryDua(sampleDua("s", "Night", "bedtime")))
        assertFalse(SleepWindowEvaluator.isSleepCategoryDua(sampleDua("t", "Travel", "travel")))
    }

    @Test
    fun `settings agent executor rejects unknown actions and invalid inputs and supports undo`() = runBlocking {
        val gateway = FakeSettingsAgentGateway(
            verifiedDuas = mapOf("bukhari_1" to sampleDua("bukhari_1", "Morning", "morning")),
        )
        val executor = SettingsAgentExecutor(gateway)

        // Unknown action rejected
        val unknown = executor.execute(AiAgentActionDto(name = "wipe_database"))
        assertTrue(unknown is AgentExecutionOutcome.Rejected)

        // Invalid interval rejected
        val badInterval = executor.execute(AiAgentActionDto(name = "set_refresh_interval", minutes = 5))
        assertTrue(badInterval is AgentExecutionOutcome.Rejected)

        // Invalid HH:mm rejected
        val badSleep = executor.execute(
            AiAgentActionDto(name = "set_sleep_schedule", enabled = true, startHHmm = "25:99", endHHmm = "05:00"),
        )
        assertTrue(badSleep is AgentExecutionOutcome.Rejected)

        // Unverified dua ID rejected
        val badPin = executor.execute(AiAgentActionDto(name = "pin_dua", id = "fake_dua_id"))
        assertTrue(badPin is AgentExecutionOutcome.Rejected)

        // All languages false rejected
        val noLang = executor.execute(
            AiAgentActionDto(name = "set_widget_languages", arabic = false, pronunciation = false, bengali = false, english = false),
        )
        assertTrue(noLang is AgentExecutionOutcome.Rejected)

        // Valid set_refresh_interval + undo
        val intervalRes = executor.execute(AiAgentActionDto(name = "set_refresh_interval", minutes = 60))
        assertTrue(intervalRes is AgentExecutionOutcome.Applied)
        assertEquals(60, gateway.config.refreshIntervalMinutes)
        assertTrue(gateway.aiSetInterval)
        assertTrue(executor.undoAction((intervalRes as AgentExecutionOutcome.Applied).chip.logId))
        assertEquals(20, gateway.config.refreshIntervalMinutes)
        assertFalse(gateway.aiSetInterval)

        // Valid pin_dua + undo
        val pinRes = executor.execute(AiAgentActionDto(name = "pin_dua", id = "bukhari_1"))
        assertTrue(pinRes is AgentExecutionOutcome.Applied)
        assertEquals("bukhari_1", gateway.pinnedDuaId)
        assertTrue(executor.undoAction((pinRes as AgentExecutionOutcome.Applied).chip.logId))
        assertNull(gateway.pinnedDuaId)

        // Valid set_background_mode + undo
        val bgRes = executor.execute(AiAgentActionDto(name = "set_background_mode", mode = "MANUAL"))
        assertTrue(bgRes is AgentExecutionOutcome.Applied)
        assertEquals(BackgroundUpdateMode.MANUAL, gateway.config.backgroundMode)
        assertTrue(executor.undoAction((bgRes as AgentExecutionOutcome.Applied).chip.logId))
        assertEquals(BackgroundUpdateMode.AI_RECOMMENDED, gateway.config.backgroundMode)

        // Valid set_countdown_visible + undo
        val cdRes = executor.execute(AiAgentActionDto(name = "set_countdown_visible", visible = false))
        assertTrue(cdRes is AgentExecutionOutcome.Applied)
        assertFalse(gateway.config.showCountdown)
        assertTrue(executor.undoAction((cdRes as AgentExecutionOutcome.Applied).chip.logId))
        assertTrue(gateway.config.showCountdown)

        // Valid add_memory + undo
        val memRes = executor.execute(AiAgentActionDto(name = "add_memory", type = "topic", text = "সকালের দোয়া"))
        assertTrue(memRes is AgentExecutionOutcome.Applied)
        assertEquals(1, gateway.memories.size)
        assertTrue(executor.undoAction((memRes as AgentExecutionOutcome.Applied).chip.logId))
        assertTrue(gateway.memories.isEmpty())
    }

    // ---------------------------------------------------------
    // Room MIGRATION_5_6 sanity test
    // ---------------------------------------------------------

    @Test
    fun `room migration 5 to 6 creates new AI tables cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_5_6_test.db"
        context.deleteDatabase(dbName)

        // Create a minimal v5 schema file
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS dummy_v5 (id TEXT PRIMARY KEY)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )
        openHelper.writableDatabase.use { db ->
            AdaptiveDuaDatabase.MIGRATION_5_6.migrate(db)
            val expectedTables = listOf("ai_search_cache", "user_memory", "ai_chat_messages", "agent_action_log")
            for (tbl in expectedTables) {
                db.query("SELECT name FROM sqlite_master WHERE type='table' AND name='$tbl'").use { cursor ->
                    assertTrue("Expected table $tbl after MIGRATION_5_6", cursor.moveToFirst())
                }
            }
        }
        openHelper.close()
        context.deleteDatabase(dbName)

        // Also verify full v6 Room schema opens and queries DAOs cleanly
        val memDb = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val id = memDb.aiChatDao().insert(
                com.example.data.local.db.AiChatMessageEntity(role = "user", content = "Hello"),
            )
            assertTrue(id > 0L)
            assertNotNull(memDb.userMemoryDao().getAll())
            assertNotNull(memDb.agentActionLogDao().getLatest(20))
            assertNull(memDb.aiSearchCacheDao().getByQueryKey("missing"))
        } finally {
            memDb.close()
        }
    }

    private fun sampleDua(
        id: String,
        titleEn: String,
        category: String,
        titleBn: String = titleEn,
        arabic: String = "اللهم",
        bn: String = "বাংলা অর্থ",
        tags: String = category,
    ) = DuaEntity(
        id = id,
        titleBn = titleBn,
        titleEn = titleEn,
        arabicText = arabic,
        bengaliPronunciation = "আল্লাহুম্মা",
        bengaliMeaning = bn,
        englishTranslation = "O Allah",
        sourceReference = "Sahih al-Bukhari 1",
        category = category,
        contextTags = tags,
        isVerified = true,
        verificationNote = "Verified",
        transliteration = "Allahumma",
        searchBlob = "$titleBn $titleEn $category $tags $bn",
    )

    private class FakeSettingsAgentGateway(
        private val verifiedDuas: Map<String, DuaEntity>,
    ) : SettingsAgentGateway {
        var config = WidgetConfig()
        var sleep = SleepScheduleConfig()
        var pinnedDuaId: String? = null
        var aiSetInterval: Boolean = false
        var aiSetSleep: Boolean = false
        val memories = linkedMapOf<String, Pair<String, String>>()
        private val logs = mutableMapOf<Long, AgentActionLogEntity>()
        private var nextLogId = 1L

        override suspend fun getWidgetConfig(): WidgetConfig = config
        override suspend fun getSleepSchedule(): SleepScheduleConfig = sleep
        override suspend fun getPinnedDuaId(): String? = pinnedDuaId
        override suspend fun getAiSetIntervalFlag(): Boolean = aiSetInterval
        override suspend fun getAiSetSleepFlag(): Boolean = aiSetSleep
        override suspend fun getVerifiedDuaById(id: String): DuaEntity? = verifiedDuas[id]

        override suspend fun setRefreshInterval(minutes: Int, setByAi: Boolean) {
            config = config.copy(refreshIntervalMinutes = minutes)
            aiSetInterval = setByAi
        }

        override suspend fun setSleepSchedule(schedule: SleepScheduleConfig, setByAi: Boolean) {
            sleep = schedule
            aiSetSleep = setByAi
        }

        override suspend fun setWidgetLanguages(arabic: Boolean, pronunciation: Boolean, bengali: Boolean, english: Boolean) {
            config = config.copy(
                showArabic = arabic,
                showBengaliPronunciation = pronunciation,
                showBengaliMeaning = bengali,
                showEnglishTranslation = english,
            )
        }

        override suspend fun setBackgroundMode(mode: BackgroundUpdateMode) {
            config = config.copy(backgroundMode = mode)
        }

        override suspend fun pinDua(dua: DuaEntity) {
            pinnedDuaId = dua.id
        }

        override suspend fun unpinDua() {
            pinnedDuaId = null
        }

        override suspend fun setCountdownVisible(visible: Boolean) {
            config = config.copy(showCountdown = visible)
        }

        override suspend fun addMemory(type: String, text: String): String {
            val id = "mem_${memories.size + 1}"
            memories[id] = type to text
            return id
        }

        override suspend fun removeMemoryById(id: String) {
            memories.remove(id)
        }

        override suspend fun removeMemoryByText(type: String?, text: String): String? {
            val entry = memories.entries.firstOrNull { it.value.second.equals(text, ignoreCase = true) }
            if (entry != null) {
                memories.remove(entry.key)
                return entry.key
            }
            return null
        }

        override suspend fun logAction(actionType: String, summaryBn: String, payloadJson: String, undoJson: String): Long {
            val id = nextLogId++
            logs[id] = AgentActionLogEntity(id, actionType, summaryBn, payloadJson, undoJson, false, 0L)
            return id
        }

        override suspend fun getActionLog(logId: Long): AgentActionLogEntity? = logs[logId]

        override suspend fun markActionUndone(logId: Long) {
            logs[logId]?.let { logs[logId] = it.copy(isUndone = true) }
        }

        override suspend fun onWidgetStateChanged() = Unit
    }
}
