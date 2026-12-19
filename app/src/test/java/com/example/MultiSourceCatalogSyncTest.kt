package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.db.AdaptiveDuaDatabase
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaVerificationStatus
import com.example.data.local.db.VerifiedSeedDuas
import com.example.data.remote.sources.AlQuranCloudDuaSource
import com.example.data.remote.sources.DuaDto
import com.example.data.remote.sources.DuaSource
import com.example.data.remote.sources.HisnAlMuslimDuaSource
import com.example.data.remote.sources.QuranComDuaSource
import com.example.data.remote.sources.QuranDuaRefItem
import com.example.data.remote.sources.QuranDuaRefLoader
import com.example.data.repository.CatalogCoverageReport
import com.example.data.repository.CatalogSyncRepository
import com.example.data.repository.DuaMergeEngine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MultiSourceCatalogSyncTest {

    @Test
    fun `contentHash uses SHA-256 hex instead of String hashCode`() {
        val hash = DuaEntity.computeContentHash(
            "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً",
            "Quran 2:201",
        )
        assertEquals(64, hash.length)
        assertTrue(hash.matches(Regex("^[0-9a-f]{64}$")))
        // Same normalized Arabic with/without diacritics produces identical SHA-256
        val hashNoDiacritics = DuaEntity.computeContentHash(
            "ربنا اتنا في الدنيا حسنة",
            "quran 2:201",
        )
        assertEquals(hash, hashNoDiacritics)
    }

    @Test
    fun `merge engine combines same quranRef from two sources into one dua and rebuilds searchBlob`() {
        val quranComDto = DuaDto(
            stableKey = "2:201",
            quranRef = "2:201",
            titleBn = "দুনিয়া ও আখিরাতের কল্যাণ",
            titleEn = "Good in Both Worlds",
            arabicText = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً",
            englishTranslation = "Our Lord, give us good in this world",
            sourceReference = "Quran 2:201",
            category = "Quranic Duas",
            contextTags = "quranic,general",
            audioUrl = "https://verses.quran.com/Alafasy/mp3/002201.mp3",
            audioSource = "Quran.com v4 (Alafasy)",
            sourceName = "Quran.com API v4",
            sourceType = DuaSourceType.QURAN_COM,
            isArabicFromVerifiedApi = true,
        )
        val alQuranCloudDto = DuaDto(
            stableKey = "2:201",
            quranRef = "2:201",
            titleBn = "দুনিয়া ও আখিরাতের কল্যাণ",
            titleEn = "Good in Both Worlds",
            arabicText = "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ",
            bengaliMeaning = "হে আমাদের প্রতিপালক, আমাদেরকে দুনিয়া ও আখিরাতে কল্যাণ দান করুন।",
            englishTranslation = "Our Lord, give us in this world that which is good and in the Hereafter that which is good.",
            sourceReference = "Surah Al-Baqarah 2:201",
            category = "Quranic Duas",
            contextTags = "morning,protection",
            audioUrl = "https://cdn.alquran.cloud/media/audio/ayah/ar.alafasy/208",
            audioSource = "Al Quran Cloud (ar.alafasy)",
            sourceName = "Al Quran Cloud",
            sourceType = DuaSourceType.AL_QURAN_CLOUD,
            isArabicFromVerifiedApi = true,
        )

        val result = DuaMergeEngine.mergeBatch(
            existing = emptyList(),
            incoming = listOf(quranComDto, alQuranCloudDto),
            nowMs = 1_000L,
        )
        assertEquals(1, result.toUpsert.size)
        assertEquals(1, result.addedCount)
        assertEquals(1, result.mergedCount)

        val merged = result.toUpsert.single()
        assertEquals("2:201", merged.quranRef)
        // Arabic and audio from Al Quran Cloud win priority
        assertTrue(merged.arabicText.contains("عَذَابَ النَّارِ"))
        assertEquals("https://cdn.alquran.cloud/media/audio/ayah/ar.alafasy/208", merged.audioUrl)
        assertTrue(merged.bengaliMeaning.contains("কল্যাণ দান করুন"))
        assertTrue(merged.sourceName.contains("Quran.com API v4"))
        assertTrue(merged.sourceName.contains("Al Quran Cloud"))
        assertTrue(merged.searchBlob.contains("2:201"))
        assertTrue(merged.searchBlob.contains("কল্যাণ"))
        assertTrue(merged.isEffectivelyVerified)
    }

    @Test
    fun `upsert preserves favorite, createdAt, ai translations, and never deletes seed duas`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val favoriteSeed = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS
                .first { it.id == "baqarah_201_rabbana" }
                .copy(
                    isFavorite = true,
                    aiBengaliTranslation = "AI note kept",
                    aiTranslationModel = "gpt-test",
                )
            val otherSeed = VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first { it.id == "bukhari_6324_sleep" }
            db.duaDao().insertAll(listOf(favoriteSeed, otherSeed))

            val partialApiSource = object : DuaSource {
                override val sourceKey = "https://api.alquran.cloud/v1"
                override val sourceDisplayName = "Al Quran Cloud"
                override suspend fun fetch(): List<DuaDto> = listOf(
                    DuaDto(
                        stableKey = "2:201",
                        quranRef = "2:201",
                        titleBn = "দুনিয়া ও আখিরাতের কল্যাণ",
                        arabicText = favoriteSeed.arabicText,
                        englishTranslation = "Good in both worlds",
                        audioUrl = "https://cdn.alquran.cloud/media/audio/ayah/ar.alafasy/208",
                        audioSource = "Al Quran Cloud (ar.alafasy)",
                        sourceName = "Al Quran Cloud",
                        sourceType = DuaSourceType.AL_QURAN_CLOUD,
                        isArabicFromVerifiedApi = true,
                    ),
                )
            }

            val repo = CatalogSyncRepository(db.duaDao(), db.usageAndSyncDao(), listOf(partialApiSource))
            val summary = repo.syncAllSources(nowMs = 2_000L)
            assertEquals(0, summary.totalAdded)
            assertEquals(1, summary.totalMerged)

            val after = db.duaDao().getAllCatalogDuas()
            assertEquals(2, after.size) // Missing seed dua NOT deleted

            val updatedFav = db.duaDao().getAnyDuaById("baqarah_201_rabbana")!!
            assertTrue("isFavorite must be preserved on upsert", updatedFav.isFavorite)
            assertEquals(favoriteSeed.createdAt, updatedFav.createdAt)
            assertEquals("AI note kept", updatedFav.aiBengaliTranslation)
            assertEquals("gpt-test", updatedFav.aiTranslationModel)
            assertEquals("https://cdn.alquran.cloud/media/audio/ayah/ar.alafasy/208", updatedFav.audioUrl)
            assertEquals("2:201", updatedFav.quranRef)
        } finally {
            db.close()
        }
    }

    @Test
    fun `failing provider is skipped safely while succeeding providers import and record errors`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, AdaptiveDuaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val failingSource = object : DuaSource {
                override val sourceKey = "https://broken.example/api"
                override val sourceDisplayName = "Broken Source"
                override suspend fun fetch(): List<DuaDto> = throw IOException("Timeout simulated")
            }
            val goodSource = object : DuaSource {
                override val sourceKey = "https://www.hisnmuslim.com/api"
                override val sourceDisplayName = "Hisn al-Muslim"
                override suspend fun fetch(): List<DuaDto> = listOf(
                    DuaDto(
                        stableKey = "hisn:27:1",
                        titleBn = "সকালের যিকির",
                        titleEn = "Morning Remembrance",
                        arabicText = "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ",
                        englishTranslation = "We have reached the morning...",
                        sourceReference = "Hisn al-Muslim #27 (1)",
                        category = "Morning",
                        audioUrl = "https://www.hisnmuslim.com/audio/75.mp3",
                        audioSource = "Hisn al-Muslim",
                        sourceName = "Hisn al-Muslim",
                        sourceType = DuaSourceType.HISN_AL_MUSLIM,
                        isArabicFromVerifiedApi = true,
                    ),
                )
            }

            val repo = CatalogSyncRepository(
                duaDao = db.duaDao(),
                usageAndSyncDao = db.usageAndSyncDao(),
                sources = listOf(failingSource, goodSource),
            )
            val summary = repo.syncAllSources(nowMs = 5_000L)
            assertEquals(1, summary.totalAdded)
            assertEquals(2, summary.results.size)
            assertNotNull(summary.results[0].errorMessage)
            assertEquals("Timeout simulated", summary.results[0].errorMessage)
            assertEquals(1, summary.coverage.hisnChaptersCovered)
            assertEquals(1, summary.coverage.withAudioCount)

            val brokenMeta = db.usageAndSyncDao().getSyncSource("https://broken.example/api")
            assertNotNull(brokenMeta)
            assertTrue(brokenMeta!!.lastStatus.startsWith("ত্রুটি"))
        } finally {
            db.close()
        }
    }

    @Test
    fun `defensive Moshi parsers handle Al Quran Cloud, QuranCom v4, and Hisn al-Muslim BOM responses`() {
        val ref = QuranDuaRefItem(ref = "2:201", titleBn = "কল্যাণের দোয়া", titleEn = "Goodness")

        val aqcJson = """
            {"code":200,"status":"OK","extra_unknown":"ignored","data":[
              {"edition":{"identifier":"quran-uthmani"},"text":"رَبَّنَا آتِنَا","surah":{"englishName":"Al-Baqarah"}},
              {"edition":{"identifier":"bn.bengali"},"text":"হে আমাদের পালনকর্তা"},
              {"edition":{"identifier":"en.sahih"},"text":"Our Lord, grant us"},
              {"edition":{"identifier":"ar.alafasy"},"audio":"https://cdn.alquran.cloud/media/audio/ayah/ar.alafasy/208"}
            ]}
        """.trimIndent()
        val aqcDto = AlQuranCloudDuaSource(listOf(ref)).parseAyahResponse(aqcJson, ref)
        assertNotNull(aqcDto)
        assertEquals("2:201", aqcDto!!.quranRef)
        assertEquals("হে আমাদের পালনকর্তা", aqcDto.bengaliMeaning)
        assertEquals("https://cdn.alquran.cloud/media/audio/ayah/ar.alafasy/208", aqcDto.audioUrl)

        val qcJson = """
            {"verse":{"id":208,"verse_key":"2:201","text_uthmani":"رَبَّنَا آتِنَا",
              "translations":[
                {"resource_id":161,"text":"হে আমাদের রব<sup foot_note=1>1</sup> আমাদেরকে কল্যাণ দিন।"},
                {"resource_id":20,"text":"Our Lord, give us good."}
              ],
              "audio":{"url":"Alafasy/mp3/002201.mp3","segments":[[0,0,10]]}
            }}
        """.trimIndent()
        val qcDto = QuranComDuaSource(listOf(ref)).parseVerseResponse(qcJson, ref)
        assertNotNull(qcDto)
        assertEquals("https://verses.quran.com/Alafasy/mp3/002201.mp3", qcDto!!.audioUrl)
        assertFalse(qcDto.bengaliMeaning.contains("<sup"))

        val hisnSource = HisnAlMuslimDuaSource()
        val bomChapters = "\uFEFF{\"English\":[{\"ID\":27,\"TITLE\":\"Morning and Evening\",\"AUDIO_URL\":\"https://hisnmuslim.com/audio/en/27.mp3\",\"UNKNOWN\":123}]}"
        val chapters = hisnSource.parseChapters(bomChapters)
        assertEquals(1, chapters.size)
        assertEquals(27, chapters.first().id)

        val bomItems = "\uFEFF{\"Morning and Evening\":[{\"ID\":1,\"ARABIC_TEXT\":\"الْحَمْدُ لِلَّهِ\",\"AUDIO\":\"http://www.hisnmuslim.com/audio/1.mp3\",\"TRANSLATED_TEXT\":\"All praise is to Allah\",\"EXTRA\":null}]}"
        val items = hisnSource.parseItems(bomItems)
        val mapped = hisnSource.mapItemToDto(27, "Morning and Evening", "", 1, items.first())
        assertNotNull(mapped)
        assertEquals("hisn:27:1", mapped!!.stableKey)
        assertEquals("https://www.hisnmuslim.com/audio/1.mp3", mapped.audioUrl)
    }

    @Test
    fun `room migration 6 to 7 adds new columns, index, and upgrades contentHash to SHA-256`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_6_7_test.db"
        context.deleteDatabase(dbName)

        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(6) {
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
                                createdAt INTEGER NOT NULL,
                                verificationStatus TEXT NOT NULL,
                                sourceType TEXT NOT NULL,
                                sourceAttribution TEXT NOT NULL,
                                contentHash TEXT NOT NULL,
                                transliteration TEXT NOT NULL,
                                translationStatus TEXT NOT NULL,
                                remoteId TEXT NOT NULL,
                                providerUpdatedAt INTEGER NOT NULL,
                                aiBengaliTranslation TEXT NOT NULL,
                                aiEnglishTranslation TEXT NOT NULL,
                                aiTranslationModel TEXT NOT NULL,
                                searchBlob TEXT NOT NULL
                            )
                            """.trimIndent(),
                        )
                        db.execSQL(
                            """
                            INSERT INTO duas VALUES (
                                'baqarah_201_rabbana','দোয়া','Goodness','رَبَّنَا آتِنَا','','অর্থ','Good','Quran 2:201',
                                'Quranic Duas','quranic',1,'Verified',1,4,'VERIFIED','SEED','','old_hash',
                                '','BENGALI_APPROVED','',0,'','','',''
                            )
                            """.trimIndent(),
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build(),
        )

        openHelper.writableDatabase.use { db ->
            AdaptiveDuaDatabase.MIGRATION_6_7.migrate(db)
            db.query("SELECT quranRef, audioUrl, audioSource, sourceName, contentHash, isFavorite FROM duas WHERE id='baqarah_201_rabbana'")
                .use { c ->
                    assertTrue(c.moveToFirst())
                    assertEquals("2:201", c.getString(0))
                    assertEquals("", c.getString(1))
                    assertEquals("", c.getString(2))
                    assertTrue(c.getString(3).isNotBlank())
                    assertEquals(64, c.getString(4).length)
                    assertEquals(1, c.getInt(5))
                }
        }
        openHelper.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun `bundled quran_duas json asset loads curated unique references`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val refs = QuranDuaRefLoader.loadFromAssets(context)
        assertTrue("Expected at least 60 Quranic dua refs, got ${refs.size}", refs.size >= 60)
        assertTrue(refs.any { it.ref == "2:201" })
        assertTrue(refs.any { it.ref == "21:87" })
        assertEquals(refs.size, refs.map { it.ref }.toSet().size)
    }

    @Test
    fun `coverage report counts quranic, audio, unverified, and hisn chapters accurately`() {
        val sample = listOf(
            VerifiedSeedDuas.INITIAL_VERIFIED_DUAS.first { it.id == "baqarah_201_rabbana" }
                .copy(audioUrl = "https://example.com/201.mp3"),
            DuaEntity(
                id = "hisn_27_1",
                titleBn = "Hisn",
                titleEn = "Hisn",
                arabicText = "الحمد لله",
                bengaliPronunciation = "",
                bengaliMeaning = "",
                englishTranslation = "Praise Allah",
                sourceReference = "Hisn #27",
                category = "Morning",
                contextTags = "hisn",
                isVerified = true,
                verificationNote = "Verified",
                remoteId = "hisn:27:1",
                audioUrl = "https://example.com/h1.mp3",
            ),
            DuaEntity(
                id = "user_note_1",
                titleBn = "Note",
                titleEn = "Note",
                arabicText = "اللهم",
                bengaliPronunciation = "",
                bengaliMeaning = "Note",
                englishTranslation = "",
                sourceReference = "Personal",
                category = "Personal",
                contextTags = "personal",
                isVerified = false,
                verificationNote = "Unverified",
                verificationStatus = DuaVerificationStatus.UNVERIFIED,
            ),
        )
        val report = CatalogCoverageReport.compute(sample)
        assertEquals(3, report.totalDuas)
        assertEquals(2, report.verifiedDuas)
        assertEquals(1, report.unverifiedDuas)
        assertEquals(1, report.quranicDuasCount)
        assertEquals(2, report.withAudioCount)
        assertEquals(1, report.withoutAudioCount)
        assertEquals(1, report.hisnChaptersCovered)
    }
}
