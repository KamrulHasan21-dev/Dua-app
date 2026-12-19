package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.audio.DuaAudioResolver
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.DuaAudioType
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.WidgetConfig
import com.example.data.remote.sources.SourceHttpHelper
import com.example.widget.AdaptiveDuaGlanceWidget
import com.example.widget.WidgetUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiVoiceAndOptimizationTest {

    private fun sampleDua(
        id: String = "d1",
        arabicText: String = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً",
        audioUrl: String = "",
    ) = DuaEntity(
        id = id,
        titleBn = "দুনিয়া ও আখিরাতের কল্যাণ",
        titleEn = "Good in Both Worlds",
        arabicText = arabicText,
        bengaliPronunciation = "রাব্বানা আতিনা",
        bengaliMeaning = "হে আমাদের রব",
        englishTranslation = "Our Lord, grant us good",
        sourceReference = "Surah Al-Baqarah 2:201",
        category = "Quranic",
        contextTags = "general",
        isVerified = true,
        verificationNote = "Verified",
        audioUrl = audioUrl,
    )

    @Test
    fun audioType_fallbackDecisionAndLabels() {
        val realDua = sampleDua(audioUrl = "https://cdn.islamic.network/quran/audio/128/ar.alafasy/208.mp3")
        val ttsDua = sampleDua(audioUrl = "")
        val emptyDua = sampleDua(arabicText = "", audioUrl = "")

        assertEquals(DuaAudioType.REAL, DuaAudioResolver.resolveAudioType(realDua, useAiVoiceFallback = true))
        assertEquals(DuaAudioType.REAL, DuaAudioResolver.resolveAudioType(realDua, useAiVoiceFallback = false))
        assertEquals(DuaAudioType.AI_TTS, DuaAudioResolver.resolveAudioType(ttsDua, useAiVoiceFallback = true))
        assertEquals(DuaAudioType.NONE, DuaAudioResolver.resolveAudioType(ttsDua, useAiVoiceFallback = false))
        assertEquals(DuaAudioType.NONE, DuaAudioResolver.resolveAudioType(emptyDua, useAiVoiceFallback = true))

        assertEquals("প্রকৃত তিলাওয়াত", DuaAudioType.REAL.labelBn)
        assertEquals("এআই/মেশিন ভয়েস", DuaAudioType.AI_TTS.labelBn)
        assertEquals("", DuaAudioType.NONE.labelBn)
        assertEquals("এটি মেশিনের তৈরি কণ্ঠ, তিলাওয়াত নয়", DuaAudioType.AI_VOICE_FIRST_USE_NOTE_BN)
    }

    @Test
    fun migration_8_to_9_addsAudioTypeBackfillsAndCreatesIndices() {
        val db = SQLiteDatabase.create(null)
        try {
            db.execSQL(
                """
                CREATE TABLE duas (
                    id TEXT NOT NULL PRIMARY KEY,
                    arabicText TEXT NOT NULL,
                    audioUrl TEXT NOT NULL,
                    isVerified INTEGER NOT NULL,
                    isFavorite INTEGER NOT NULL,
                    verificationStatus TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "INSERT INTO duas VALUES ('d_real', 'بِسْمِ اللَّهِ', 'https://example.com/a.mp3', 1, 0, 'VERIFIED')",
            )
            db.execSQL(
                "INSERT INTO duas VALUES ('d_tts', 'بِسْمِ اللَّهِ', '', 1, 1, 'VERIFIED')",
            )
            db.execSQL(
                "INSERT INTO duas VALUES ('d_none', '', '', 1, 0, 'VERIFIED')",
            )

            // Wrap SQLiteDatabase using FrameworkSQLiteOpenHelperFactory via a tiny in-memory SupportSQLiteDatabase adapter
            val context = ApplicationProvider.getApplicationContext<Context>()
            val dbName = "test_mig_8_9.db"
            context.deleteDatabase(dbName)
            val helper = FrameworkSQLiteOpenHelperFactory().create(
                SupportSQLiteOpenHelper.Configuration.builder(context)
                    .name(dbName)
                    .callback(object : SupportSQLiteOpenHelper.Callback(8) {
                        override fun onCreate(supportDb: SupportSQLiteDatabase) {
                            supportDb.execSQL(
                                """
                                CREATE TABLE duas (
                                    id TEXT NOT NULL PRIMARY KEY,
                                    arabicText TEXT NOT NULL,
                                    audioUrl TEXT NOT NULL,
                                    isVerified INTEGER NOT NULL,
                                    isFavorite INTEGER NOT NULL,
                                    verificationStatus TEXT NOT NULL
                                )
                                """.trimIndent(),
                            )
                            supportDb.execSQL(
                                "INSERT INTO duas VALUES ('d_real', 'بِسْمِ اللَّهِ', 'https://example.com/a.mp3', 1, 0, 'VERIFIED')",
                            )
                            supportDb.execSQL(
                                "INSERT INTO duas VALUES ('d_tts', 'بِسْمِ اللَّهِ', '', 1, 1, 'VERIFIED')",
                            )
                            supportDb.execSQL(
                                "INSERT INTO duas VALUES ('d_none', '', '', 1, 0, 'VERIFIED')",
                            )
                        }

                        override fun onUpgrade(
                            supportDb: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int,
                        ) = Unit
                    })
                    .build(),
            )
            val supportDb = helper.writableDatabase
            AdaptiveDuaDatabase.MIGRATION_8_9.migrate(supportDb)

            val types = mutableMapOf<String, String>()
            supportDb.query("SELECT id, audioType FROM duas").use { c ->
                while (c.moveToNext()) {
                    types[c.getString(0)] = c.getString(1)
                }
            }
            assertEquals("REAL", types["d_real"])
            assertEquals("AI_TTS", types["d_tts"])
            assertEquals("NONE", types["d_none"])

            val indices = mutableSetOf<String>()
            supportDb.query("PRAGMA index_list('duas')").use { c ->
                while (c.moveToNext()) {
                    indices.add(c.getString(1))
                }
            }
            assertTrue(indices.contains("index_duas_audioType"))
            assertTrue(indices.contains("index_duas_isVerified"))
            assertTrue(indices.contains("index_duas_isFavorite"))
            assertTrue(indices.contains("index_duas_verificationStatus"))
            helper.close()
            context.deleteDatabase(dbName)
        } finally {
            db.close()
        }
    }

    @Test
    fun sharedOkHttpClient_isSingleton() {
        val first = SourceHttpHelper.sharedClient()
        val second = SourceHttpHelper.createClient()
        assertSame(first, second)
    }

    @Test
    fun widgetBgCacheKey_andSkipUpdateFingerprint_behaveCorrectly() {
        val cfgA = WidgetConfig(solidColorHex = 0xFF102030)
        val cfgB = WidgetConfig(solidColorHex = 0xFF203040)

        val keyA = AdaptiveDuaGlanceWidget.buildBgCacheKey(300, 150, cfgA, needsBakedCorners = false)
        val keyASame = AdaptiveDuaGlanceWidget.buildBgCacheKey(300, 150, cfgA, needsBakedCorners = false)
        val keyB = AdaptiveDuaGlanceWidget.buildBgCacheKey(300, 150, cfgB, needsBakedCorners = false)
        val keyResized = AdaptiveDuaGlanceWidget.buildBgCacheKey(400, 200, cfgA, needsBakedCorners = false)

        assertEquals(keyA, keyASame)
        assertTrue(keyA != keyB)
        assertTrue(keyA != keyResized)

        val dua = sampleDua()
        val fp1 = WidgetUpdater.computeRenderFingerprint(dua, cfgA, "LIKE", null, true, 100L)
        val fp1Dup = WidgetUpdater.computeRenderFingerprint(dua, cfgA, "LIKE", null, true, 100L)
        val fpReactionChanged = WidgetUpdater.computeRenderFingerprint(dua, cfgA, "DISLIKE", null, true, 100L)
        val fpVoiceChanged = WidgetUpdater.computeRenderFingerprint(dua, cfgA, "LIKE", null, false, 100L)

        assertTrue(WidgetUpdater.shouldSkipUpdate(fp1, fp1Dup))
        assertFalse(WidgetUpdater.shouldSkipUpdate(null, fp1))
        assertFalse(WidgetUpdater.shouldSkipUpdate(fp1, fpReactionChanged))
        assertFalse(WidgetUpdater.shouldSkipUpdate(fp1, fpVoiceChanged))
    }

    @Test
    fun applicationOnCreate_completesFastWithoutBlockingMainThread() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val startNs = System.nanoTime()
        app.onCreate()
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
        assertTrue("Application.onCreate took ${elapsedMs}ms (expected < 1000ms)", elapsedMs < 1000L)
    }
}
