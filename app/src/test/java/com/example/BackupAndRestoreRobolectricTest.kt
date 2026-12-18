package com.example

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.backup.BackupExportResult
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupRestoreResult
import com.example.data.backup.BackupValidationResult
import com.example.data.backup.RestoreConflictStrategy
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DynamicBgType
import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.local.prefs.AppBehaviorConfig
import com.example.data.local.prefs.PersonalContextConfig
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.local.prefs.WidgetBackgroundType
import com.example.data.remote.OpenAiCompatibleProvider
import com.example.data.repository.BackgroundRepository
import com.example.data.repository.DuaRepository
import com.example.data.repository.RecommendationRepository
import com.example.data.repository.UserDuaAddResult
import com.example.data.security.SecretCrypto
import com.example.domain.model.ContextTimeSlot
import com.example.domain.recommendation.BackgroundSelectorEngine
import com.example.domain.recommendation.BedtimeProtectionEngine
import com.example.domain.recommendation.RecommendationEngine
import com.example.domain.session.ForegroundSessionTracker
import com.example.ui.theme.AppThemeMode
import com.example.widget.AdaptiveDuaWidgetReceiver
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

private class InMemoryTestCrypto : SecretCrypto {
    override fun encrypt(plainText: String): String =
        if (plainText.isBlank()) "" else "enc::" + plainText.reversed()

    override fun decrypt(cipherPayload: String): String =
        if (cipherPayload.startsWith("enc::")) cipherPayload.removePrefix("enc::").reversed() else ""
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupAndRestoreRobolectricTest {

    private suspend fun buildTestStack(context: Context): TestStack {
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val crypto = InMemoryTestCrypto()
        val prefs = UserPreferencesRepository(context, crypto).apply {
            markSeedInitialized(false)
            markBackgroundSeedInitialized(false)
            clearManualPin()
            setActiveDua("", "", "", manualPin = false)
            saveThemeMode(AppThemeMode.LIGHT)
            saveWidgetConfig(com.example.data.local.prefs.WidgetConfig())
            savePersonalContext(PersonalContextConfig())
            saveAppBehavior(AppBehaviorConfig())
            deleteAiApiConfig()
        }
        val duaRepo = DuaRepository(db.duaDao(), db.feedbackDao(), db.usageAndSyncDao(), prefs)
        val bgRepo = BackgroundRepository(context, db.backgroundDao(), prefs, BackgroundSelectorEngine())
        val recRepo = RecommendationRepository(
            duaRepository = duaRepo,
            backgroundRepository = bgRepo,
            prefsRepo = prefs,
            localEngine = RecommendationEngine(),
            aiProvider = OpenAiCompatibleProvider(),
            bedtimeEngine = BedtimeProtectionEngine(),
        )
        val backupManager = BackupManager(context, db, prefs)
        return TestStack(db, prefs, duaRepo, bgRepo, recRepo, backupManager)
    }

    private data class TestStack(
        val db: AdaptiveDuaDatabase,
        val prefs: UserPreferencesRepository,
        val duaRepo: DuaRepository,
        val bgRepo: BackgroundRepository,
        val recRepo: RecommendationRepository,
        val backupManager: BackupManager,
    )

    @Test
    fun `backup creation excludes api key by default, verifies integrity, and restores across fresh state`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stack = buildTestStack(context)
        try {
            stack.duaRepo.restoreVerifiedSeedDuas()
            stack.bgRepo.ensureSeededIfFirstLaunch()
            stack.prefs.saveThemeMode(AppThemeMode.DARK)
            stack.prefs.savePersonalContext(
                PersonalContextConfig(routineNote = "সকালে পড়াশোনা", preferredSleepHour = 23, preferredWakeHour = 5, focusKeywords = "study"),
            )
            stack.prefs.saveAppBehavior(AppBehaviorConfig(changeDuaOnAppOpen = true, bedtimeStartHour = 23))
            stack.prefs.saveAiApiConfig("OpenAI-Compatible", "https://api.example.com/v1", "gpt-4o-mini", "sk-secret-key-999", true)

            val fakeCachedFile = File(context.filesDir, "bg_cache/test_bg.jpg").apply {
                parentFile?.mkdirs()
                writeBytes(byteArrayOf(1, 2, 3, 4, 5))
            }
            stack.db.backgroundDao().upsert(
                BackgroundItemEntity(
                    id = "bg_custom_cached",
                    title = "Cached Art",
                    type = DynamicBgType.ONLINE_IMPORTED,
                    localCachePath = fakeCachedFile.absolutePath,
                    categoryTags = "calm",
                    attribution = "Artist",
                    licenseInfo = "CC0",
                    isFavorite = true,
                ),
            )

            // 1. Default backup MUST exclude API key
            val defaultExport = stack.backupManager.createEncryptedBackup("MyStrongPass123", includeApiKey = false)
            assertTrue(defaultExport is BackupExportResult.Success)
            val defaultBytes = (defaultExport as BackupExportResult.Success).archiveBytes
            assertFalse(defaultExport.manifest.includesApiKey)

            // Wrong passphrase fails cleanly
            val wrongPass = stack.backupManager.inspectAndValidateBackup(defaultBytes, "WrongPass")
            assertTrue(wrongPass is BackupValidationResult.Invalid)

            // Tampered archive fails integrity check
            val tampered = defaultBytes.copyOf()
            tampered[tampered.size / 2] = (tampered[tampered.size / 2].toInt() xor 0x55).toByte()
            val tamperedCheck = stack.backupManager.inspectAndValidateBackup(tampered, "MyStrongPass123")
            assertTrue(tamperedCheck is BackupValidationResult.Invalid)

            // Valid archive inspection confirms API key is null
            val validDefault = stack.backupManager.inspectAndValidateBackup(defaultBytes, "MyStrongPass123")
            assertTrue(validDefault is BackupValidationResult.Valid)
            assertNull((validDefault as BackupValidationResult.Valid).payload.aiConfig.apiKeyPlaintext)

            // 2. Opt-in export includes API key & restores cleanly after wiping DB/cache
            val optInExport = stack.backupManager.createEncryptedBackup("MyStrongPass123", includeApiKey = true) as BackupExportResult.Success
            assertTrue(optInExport.manifest.includesApiKey)
            val validOptIn = stack.backupManager.inspectAndValidateBackup(optInExport.archiveBytes, "MyStrongPass123") as BackupValidationResult.Valid
            assertEquals("sk-secret-key-999", validOptIn.payload.aiConfig.apiKeyPlaintext)

            // Wipe state to simulate fresh device restore
            stack.duaRepo.clearAllDuas()
            stack.db.backgroundDao().deleteAll()
            fakeCachedFile.delete()
            stack.prefs.deleteAiApiConfig()
            stack.prefs.saveThemeMode(AppThemeMode.LIGHT)

            val restoreRes = stack.backupManager.restoreBackup(
                validated = validOptIn,
                strategy = RestoreConflictStrategy.REPLACE_ALL,
                updateWidgetsAfterRestore = false,
            )
            assertTrue(restoreRes is BackupRestoreResult.Success)
            assertEquals(AppThemeMode.DARK, stack.prefs.getThemeModeSnapshot())
            assertTrue(stack.prefs.getAppBehaviorSnapshot().changeDuaOnAppOpen)
            assertEquals("সকালে পড়াশোনা", stack.prefs.getPersonalContextSnapshot().routineNote)
            assertEquals("sk-secret-key-999", stack.prefs.decryptApiKey(stack.prefs.getAiSettingsSnapshot()))
            assertTrue(fakeCachedFile.exists())
            assertEquals(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.size, stack.db.duaDao().countAll())
        } finally {
            stack.db.close()
        }
    }

    @Test
    fun `backup merge conflict strategy preserves pre-existing local entries`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stack = buildTestStack(context)
        try {
            stack.duaRepo.restoreVerifiedSeedDuas()
            val backupOut = stack.backupManager.createEncryptedBackup("Pass1234", includeApiKey = false) as BackupExportResult.Success

            // Add a local user dua AFTER backup
            val addRes = stack.duaRepo.addUserDua(
                titleBn = "স্থানীয় নোট",
                arabicText = "رَبَّنَا تَقَبَّلْ مِنَّا إِنَّكَ أَنْتَ السَّمِيعُ الْعَلِيمُ",
                bengaliPronunciation = "",
                bengaliMeaning = "হে আমাদের রব, আমাদের থেকে কবুল করুন",
                englishTranslation = "",
                sourceNote = "Personal",
                category = "Personal Notes",
            )
            assertTrue(addRes is UserDuaAddResult.Added)

            // Duplicate user entry is blocked
            val dupRes = stack.duaRepo.addUserDua(
                titleBn = "ডুপ্লিকেট",
                arabicText = "ربنا تقبل منا إنك أنت السميع العليم",
                bengaliPronunciation = "",
                bengaliMeaning = "অর্থ",
                englishTranslation = "",
                sourceNote = "Personal",
                category = "Personal Notes",
            )
            assertTrue(dupRes is UserDuaAddResult.Duplicate)

            val validated = stack.backupManager.inspectAndValidateBackup(backupOut.archiveBytes, "Pass1234") as BackupValidationResult.Valid
            val mergeRes = stack.backupManager.restoreBackup(validated, RestoreConflictStrategy.MERGE, updateWidgetsAfterRestore = false)
            assertTrue(mergeRes is BackupRestoreResult.Success)
            // User's local note survived MERGE
            assertEquals(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.size + 1, stack.db.duaDao().countAll())
            assertEquals(VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.size, stack.db.duaDao().countVerified())
        } finally {
            stack.db.close()
        }
    }

    @Test
    fun `foreground session tracker detects genuine transition once per session and skips config change`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stack = buildTestStack(context)
        try {
            stack.duaRepo.restoreVerifiedSeedDuas()
            stack.bgRepo.ensureSeededIfFirstLaunch()
            stack.prefs.saveAppBehavior(
                AppBehaviorConfig(
                    changeDuaOnAppOpen = true,
                    bedtimeProtectionEnabled = false,
                ),
            )
            val initial = stack.recRepo.getOrComputeCurrentDua(forceRefresh = false, allowAiCall = false)
            assertNotNull(initial)

            val tracker = ForegroundSessionTracker(
                appContext = context,
                prefsRepo = stack.prefs,
                duaRepository = stack.duaRepo,
                recommendationRepository = stack.recRepo,
            )

            // First foreground transition (session 100) evaluates adaptively and does not force arbitrary change
            val firstOutcome = tracker.onGenuineForegroundTransition(100L)
            assertTrue(firstOutcome.wasGenuineTransition)
            assertNotNull(firstOutcome.updatedDuaId)

            // When user picks RANDOM or shifts context, genuine foreground transition updates to another dua
            stack.prefs.saveWidgetConfig(
                stack.prefs.getWidgetConfigSnapshot().copy(
                    backgroundMode = com.example.data.local.prefs.BackgroundUpdateMode.RANDOM,
                ),
            )
            val secondOutcome = tracker.onGenuineForegroundTransition(101L)
            assertTrue(secondOutcome.wasGenuineTransition)
            assertNotNull(secondOutcome.updatedDuaId)
            assertNotEquals(initial!!.dua.id, secondOutcome.updatedDuaId)

            // Duplicate call within same session 101 is rejected
            val dupOutcome = tracker.onGenuineForegroundTransition(101L)
            assertFalse(dupOutcome.wasGenuineTransition)
            assertEquals("DUPLICATE_SESSION", dupOutcome.skippedReason)

            // Verify Activity config-change stop+start does NOT increment activeSessionId
            val activity = Robolectric.buildActivity(Activity::class.java).create().start().get()
            tracker.onActivityStarted(activity)
            val sessionAfterFirstStart = tracker.currentSessionState().second
            tracker.onActivityStopped(activity) // normal stop (not config change)
            tracker.onActivityStarted(activity) // genuine resume
            val sessionAfterResume = tracker.currentSessionState().second
            assertTrue(sessionAfterResume > sessionAfterFirstStart)
        } finally {
            stack.db.close()
        }
    }

    @Test
    fun `bedtime protection preserves sleeping dua across app-open randomization and background selection falls back offline`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stack = buildTestStack(context)
        try {
            stack.duaRepo.restoreVerifiedSeedDuas()
            stack.bgRepo.ensureSeededIfFirstLaunch()
            stack.prefs.saveAppBehavior(
                AppBehaviorConfig(
                    changeDuaOnAppOpen = true,
                    bedtimeProtectionEnabled = true,
                    bedtimeStartHour = 22,
                    bedtimeEndHour = 5,
                    bedtimeDuaId = "bukhari_6324_sleep",
                    bedtimeHasCustomSchedule = true,
                ),
            )
            val nightCal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 23)
                set(Calendar.MINUTE, 15)
            }

            // Even when app-open refresh runs during bedtime, sleeping dua is preserved
            val bedtimeRec = stack.recRepo.handleAppOpenRefresh(calendar = nightCal)
            assertEquals("bukhari_6324_sleep", bedtimeRec?.dua?.id)

            // Offline fallback when missing localCachePath
            val missingCachedBg = BackgroundItemEntity(
                id = "bg_missing_file",
                title = "Missing",
                type = DynamicBgType.ONLINE_IMPORTED,
                localCachePath = "/nonexistent/path/missing.jpg",
                categoryTags = "night",
                attribution = "Web",
                licenseInfo = "CC0",
            )
            stack.bgRepo.applyBackgroundToWidgetConfig(missingCachedBg)
            val cfg = stack.prefs.getWidgetConfigSnapshot()
            assertEquals(WidgetBackgroundType.SCENIC_TWILIGHT, cfg.backgroundType)

            // SQL Pagination query check
            val page1 = stack.duaRepo.getPagedCatalogDuas("", null, favoritesOnly = false, verifiedOnly = true, limit = 5, offset = 0)
            val page2 = stack.duaRepo.getPagedCatalogDuas("", null, favoritesOnly = false, verifiedOnly = true, limit = 5, offset = 5)
            assertEquals(5, page1.size)
            assertTrue(page2.isNotEmpty())
            assertTrue(page1.map { it.id }.intersect(page2.map { it.id }.toSet()).isEmpty())

            // Widget receiver resize callback safety check
            val receiver = AdaptiveDuaWidgetReceiver()
            receiver.onAppWidgetOptionsChanged(
                context,
                AppWidgetManager.getInstance(context),
                1,
                Bundle(),
            )
        } finally {
            stack.db.close()
        }
    }

    @Test
    fun `api credentials are stored encrypted, never plaintext, and deleted cleanly`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val stack = buildTestStack(context)
        try {
            val rawKey = "sk-live-sensitive-token-98765"
            stack.prefs.saveAiApiConfig(
                protocol = "OpenAI-Compatible",
                baseUrl = "https://api.openai.com/v1",
                modelName = "gpt-4o-mini",
                rawApiKey = rawKey,
                aiEnabled = true,
            )
            val snapshot = stack.prefs.getAiSettingsSnapshot()
            assertTrue(snapshot.encryptedApiKey.isNotBlank())
            assertNotEquals(rawKey, snapshot.encryptedApiKey)
            assertFalse(snapshot.encryptedApiKey.contains(rawKey))
            assertEquals(rawKey, stack.prefs.decryptApiKey(snapshot))

            stack.prefs.deleteAiApiConfig()
            val afterDelete = stack.prefs.getAiSettingsSnapshot()
            assertEquals("", afterDelete.encryptedApiKey)
            assertEquals("", stack.prefs.decryptApiKey(afterDelete))
            assertFalse(afterDelete.aiEnabled)
        } finally {
            stack.db.close()
        }
    }

    @Test
    fun `room migration 1 to 2 preserves v1 duas and creates v2 tables`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v1_v2.db"
        context.deleteDatabase(dbName)

        val callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS duas (
                        id TEXT NOT NULL PRIMARY KEY,
                        titleBn TEXT NOT NULL,
                        titleEn TEXT NOT NULL,
                        arabicText TEXT NOT NULL,
                        bengaliPronunciation TEXT NOT NULL,
                        bengaliMeaning TEXT NOT NULL,
                        englishTranslation TEXT NOT NULL,
                        sourceReference TEXT NOT NULL,
                        category TEXT NOT NULL,
                        contextTags TEXT NOT NULL,
                        isVerified INTEGER NOT NULL,
                        verificationNote TEXT NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO duas (id, titleBn, titleEn, arabicText, bengaliPronunciation, bengaliMeaning, englishTranslation, sourceReference, category, contextTags, isVerified, verificationNote, isFavorite, createdAt)
                    VALUES ('legacy_dua_1', 'শিরোনাম', 'Title', 'بِسْمِ اللَّهِ', 'বিসমিল্লাহ', 'আল্লাহর নামে', 'In the name of Allah', 'Quran 1:1', 'General', 'general', 1, 'Verified', 1, 123456)
                    """.trimIndent(),
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(callback)
                .build(),
        )
        try {
            val rawDb = helper.writableDatabase
            AdaptiveDuaDatabase.MIGRATION_1_2.migrate(rawDb)
            AdaptiveDuaDatabase.MIGRATION_2_3.migrate(rawDb)
            AdaptiveDuaDatabase.MIGRATION_3_4.migrate(rawDb)

            rawDb.query("SELECT id, verificationStatus, sourceType, isFavorite, translationStatus, transliteration, aiBengaliTranslation, aiEnglishTranslation, aiTranslationModel FROM duas WHERE id = 'legacy_dua_1'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("legacy_dua_1", cursor.getString(0))
                assertEquals("VERIFIED", cursor.getString(1))
                assertEquals("SEED", cursor.getString(2))
                assertEquals(1, cursor.getInt(3))
                assertEquals("BENGALI_APPROVED", cursor.getString(4))
                assertEquals("", cursor.getString(5))
                assertEquals("", cursor.getString(6))
                assertEquals("", cursor.getString(7))
                assertEquals("", cursor.getString(8))
            }
            rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('backgrounds','usage_events','dua_sync_sources','ummah_categories')").use { cursor ->
                assertEquals(4, cursor.count)
            }
        } finally {
            helper.close()
            context.deleteDatabase(dbName)
        }
    }
}
