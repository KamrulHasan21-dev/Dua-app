package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.audio.SleepTimerAction
import com.example.audio.SleepTimerController
import com.example.audio.SleepTimerOption
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.QuranAyahEntity
import com.example.data.local.prefs.ReciterOption
import com.example.data.local.prefs.UserPreferencesRepository
import com.example.data.remote.sources.QuranReaderApi
import com.example.data.repository.QuranRepository
import com.example.data.security.SecretCrypto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QuranAndSleepTimerTest {

    private class FakeCrypto : SecretCrypto {
        override fun encrypt(plainText: String): String = plainText
        override fun decrypt(cipherText: String): String = cipherText
    }

    @Test
    fun `bundled quran_surahs asset has exactly 114 surahs summing to 6236 ayahs`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefs = UserPreferencesRepository(context, FakeCrypto())
            val repo = QuranRepository(context, db.quranDao(), prefs)
            val json = context.assets.open(QuranRepository.SURAHS_ASSET_PATH).bufferedReader().use { it.readText() }
            val surahs = repo.parseSurahSeedJson(json)
            assertEquals(114, surahs.size)
            assertEquals((1..114).toList(), surahs.map { it.number }.sorted())
            assertEquals(6236, surahs.sumOf { it.ayahCount })
        } finally {
            db.close()
        }
    }

    @Test
    fun `surah search supports bengali, english, arabic without diacritics, ascii and bengali numbers, and juz filter`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val prefs = UserPreferencesRepository(context, FakeCrypto())
            val repo = QuranRepository(context, db.quranDao(), prefs)
            val json = context.assets.open(QuranRepository.SURAHS_ASSET_PATH).bufferedReader().use { it.readText() }
            val surahs = repo.parseSurahSeedJson(json)

            assertEquals(1, QuranRepository.filterSurahs(surahs, "ফাতিহা").first().number)
            assertEquals(2, QuranRepository.filterSurahs(surahs, "baqarah").first().number)
            assertEquals(18, QuranRepository.filterSurahs(surahs, "الكهف").first().number)
            assertEquals(112, QuranRepository.filterSurahs(surahs, "112").first().number)
            assertEquals(112, QuranRepository.filterSurahs(surahs, "১১২").first().number)

            val juz30 = QuranRepository.filterSurahs(surahs, "", juzFilter = 30)
            assertTrue(juz30.isNotEmpty())
            assertTrue(juz30.all { it.startJuz == 30 })
            assertEquals(78, juz30.first().number)
            assertEquals(114, juz30.last().number)
        } finally {
            db.close()
        }
    }

    @Test
    fun `quran reader api parses al quran cloud editions and quran com v4 fallback verbatim`() {
        val api = QuranReaderApi()
        val alQuranJson = """
            {
              "code": 200,
              "status": "OK",
              "data": [
                {
                  "number": 112,
                  "edition": {"identifier": "quran-uthmani", "language": "ar"},
                  "ayahs": [
                    {"number": 6222, "numberInSurah": 1, "text": "قُلْ هُوَ اللَّهُ أَحَدٌ", "juz": 30, "page": 604}
                  ]
                },
                {
                  "number": 112,
                  "edition": {"identifier": "bn.bengali", "language": "bn"},
                  "ayahs": [
                    {"number": 6222, "numberInSurah": 1, "text": "বলুন, তিনি আল্লাহ, এক।", "juz": 30, "page": 604}
                  ]
                },
                {
                  "number": 112,
                  "edition": {"identifier": "en.sahih", "language": "en"},
                  "ayahs": [
                    {"number": 6222, "numberInSurah": 1, "text": "Say, \"He is Allah, [who is] One,\"", "juz": 30, "page": 604}
                  ]
                }
              ]
            }
        """.trimIndent()

        val parsedPrimary = api.parseAlQuranCloudSurahResponse(alQuranJson, 112)
        assertEquals(1, parsedPrimary.size)
        val a1 = parsedPrimary.first()
        assertEquals(112, a1.surahNumber)
        assertEquals(1, a1.ayahNumber)
        assertEquals(6222, a1.globalNumber)
        assertEquals("قُلْ هُوَ اللَّهُ أَحَدٌ", a1.arabicText)
        assertEquals("বলুন, তিনি আল্লাহ, এক।", a1.bengaliText)
        assertEquals(30, a1.juz)
        assertEquals(604, a1.page)
        assertEquals(
            "https://cdn.islamic.network/quran/audio/128/${ReciterOption.DEFAULT_EDITION_ID}/6222.mp3",
            a1.audioUrl,
        )

        val quranComJson = """
            {
              "verses": [
                {
                  "id": 6222,
                  "verse_number": 1,
                  "text_uthmani": "قُلْ هُوَ ٱللَّهُ أَحَدٌ",
                  "juz_number": 30,
                  "page_number": 604,
                  "translations": [
                    {"resource_id": 161, "text": "বলুন, তিনিই আল্লাহ<sup foot_note=1>1</sup>"},
                    {"resource_id": 20, "text": "Say, &quot;He is Allah, One.&quot;"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val parsedFallback = api.parseQuranComChapterResponse(quranComJson, 112)
        assertEquals(1, parsedFallback.size)
        assertEquals("قُلْ هُوَ ٱللَّهُ أَحَدٌ", parsedFallback.first().arabicText)
        assertEquals("বলুন, তিনিই আল্লাহ", parsedFallback.first().bengaliText)
        assertEquals("Say, \"He is Allah, One.\"", parsedFallback.first().englishText)
        assertEquals("Quran.com API v4", parsedFallback.first().sourceName)

        assertTrue(api.parseAlQuranCloudSurahResponse("{bad json", 1).isEmpty())
    }

    @Test
    fun `room migration 7 to 8 creates isolated quran tables and preserves bookmarks on re-save`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "quran_mig_7_8_test.db"
        context.deleteDatabase(dbName)
        val callback = object : SupportSQLiteOpenHelper.Callback(7) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS duas (
                        id TEXT NOT NULL PRIMARY KEY, titleBn TEXT NOT NULL, titleEn TEXT NOT NULL,
                        arabicText TEXT NOT NULL, bengaliPronunciation TEXT NOT NULL, bengaliMeaning TEXT NOT NULL,
                        englishTranslation TEXT NOT NULL, sourceReference TEXT NOT NULL, category TEXT NOT NULL,
                        contextTags TEXT NOT NULL, isVerified INTEGER NOT NULL, verificationNote TEXT NOT NULL,
                        isFavorite INTEGER NOT NULL, createdAt INTEGER NOT NULL, verificationStatus TEXT NOT NULL,
                        sourceType TEXT NOT NULL, sourceAttribution TEXT NOT NULL, contentHash TEXT NOT NULL,
                        transliteration TEXT NOT NULL, translationStatus TEXT NOT NULL, remoteId TEXT NOT NULL,
                        providerUpdatedAt INTEGER NOT NULL, aiBengaliTranslation TEXT NOT NULL,
                        aiEnglishTranslation TEXT NOT NULL, aiTranslationModel TEXT NOT NULL,
                        quranRef TEXT NOT NULL, audioUrl TEXT NOT NULL, audioSource TEXT NOT NULL,
                        sourceName TEXT NOT NULL, searchBlob TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(dbName).callback(callback).build(),
        )
        val sqliteDb = helper.writableDatabase
        AdaptiveDuaDatabase.MIGRATION_7_8.migrate(sqliteDb)
        sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name IN ('quran_surah', 'quran_ayah')").use { c ->
            val tables = mutableSetOf<String>()
            while (c.moveToNext()) tables.add(c.getString(0))
            assertEquals(setOf("quran_surah", "quran_ayah"), tables)
        }
        helper.close()
        context.deleteDatabase(dbName)

        // Verify bookmark preservation across re-download and isolation from duas table
        val roomDb = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val ayah = QuranAyahEntity(
                surahNumber = 1,
                ayahNumber = 1,
                globalNumber = 1,
                arabicText = "بِسْمِ اللَّهِ الرَّحْمَٰنِ الرَّحِيمِ",
                bengaliText = "পরম করুণাময় অসীম দয়ালু আল্লাহর নামে।",
                englishText = "In the name of Allah.",
                juz = 1,
                page = 1,
            )
            roomDb.quranDao().saveSurahAyahsPreservingBookmarks(1, listOf(ayah), 100L)
            roomDb.quranDao().setAyahBookmarked(1, 1, true)
            roomDb.quranDao().saveSurahAyahsPreservingBookmarks(1, listOf(ayah.copy(isBookmarked = false)), 200L)
            assertTrue(roomDb.quranDao().getAyah(1, 1)!!.isBookmarked)
            assertEquals(0, roomDb.duaDao().getVerifiedDuas().size)
        } finally {
            roomDb.close()
        }
    }

    @Test
    fun `last read position persists reliably in datastore`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = UserPreferencesRepository(context, FakeCrypto())
        prefs.saveQuranLastRead(surahNumber = 36, ayahNumber = 12, surahNameBn = "ইয়াসীন", updatedAt = 999L)
        val saved = prefs.getQuranLastReadSnapshot()
        assertTrue(saved.hasPosition)
        assertEquals(36, saved.surahNumber)
        assertEquals(12, saved.ayahNumber)
        assertEquals("ইয়াসীন", saved.surahNameBn)
    }

    @Test
    fun `sleep timer handles elapsed time, 20s fade, pause-resume, cancel, surah-end, n-surahs, and process restart`() {
        var nowMs = 1_000_000L
        val timer = SleepTimerController(clock = { nowMs }, fadeDurationMs = 20_000L)

        // 15 minute countdown + 20s fade
        timer.start(SleepTimerOption.DurationMinutes(15), currentSurahNumber = 1)
        assertTrue(timer.isActive)
        val startTick = timer.evaluateTick()
        assertEquals(15 * 60_000L, startTick.remainingMs)
        assertFalse(startTick.isFading)
        assertEquals(1.0f, startTick.volumeFactor, 0.001f)

        // Advance to 10s remaining -> midpoint of 20s fade (volume = 0.5f)
        nowMs += 15 * 60_000L - 10_000L
        val fadeTick = timer.evaluateTick()
        assertTrue(fadeTick.isFading)
        assertEquals(0.5f, fadeTick.volumeFactor, 0.01f)
        assertFalse(fadeTick.shouldStop)

        // Pause freezes remaining time
        timer.onPlaybackPaused()
        nowMs += 60_000L
        val pausedTick = timer.evaluateTick()
        assertEquals(10_000L, pausedTick.remainingMs)

        // Resume restarts absolute clock from paused remainder
        timer.onPlaybackResumed()
        val snapshot = timer.toSnapshot()
        assertEquals(nowMs + 10_000L, snapshot.endTimeEpochMs)

        // Simulate app killed and restarted after time elapsed
        nowMs += 15_000L
        val restored = SleepTimerController(clock = { nowMs })
        val restoredTick = restored.restore(snapshot)
        assertTrue(restoredTick.shouldStop)
        assertEquals(0.0f, restoredTick.volumeFactor, 0.001f)

        // End of surah mode
        timer.start(SleepTimerOption.EndOfSurah, currentSurahNumber = 67)
        assertEquals(SleepTimerAction.Continue, timer.onAyahCompleted(isLastAyahInSurah = false))
        assertEquals(SleepTimerAction.StopNow, timer.onAyahCompleted(isLastAyahInSurah = true))

        // After 2 surahs mode
        timer.start(SleepTimerOption.AfterNSurahs(2), currentSurahNumber = 112)
        assertEquals(SleepTimerAction.Continue, timer.onSurahCompleted())
        assertEquals(1, timer.surahsRemaining)
        assertEquals(SleepTimerAction.StopNow, timer.onSurahCompleted())

        // Cancel clears state
        timer.start(SleepTimerOption.DurationMinutes(30), 1)
        timer.cancel()
        assertFalse(timer.isActive)
        assertEquals(SleepTimerOption.Off, timer.activeOption)

        // Bengali time formatting
        assertEquals("০১:৩০", SleepTimerController.formatRemainingBn(90_000L, "MIN_30"))
        assertEquals("এই সূরা শেষে", SleepTimerController.formatRemainingBn(0L, "END_OF_SURAH"))
        assertEquals("২ সূরা বাকি", SleepTimerController.formatRemainingBn(0L, "AFTER_N_SURAHS:2", surahsRemaining = 2))
    }
}
