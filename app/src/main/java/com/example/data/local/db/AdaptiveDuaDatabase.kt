package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DuaEntity::class,
        FeedbackEntity::class,
        RecommendationHistoryEntity::class,
        PreferenceProfileEntity::class,
        BackgroundItemEntity::class,
        AppUsageEventEntity::class,
        DuaSyncSourceEntity::class,
        DuaCategoryEntity::class,
        AiSearchCacheEntity::class,
        UserMemoryEntity::class,
        AiChatMessageEntity::class,
        AgentActionLogEntity::class,
        QuranSurahEntity::class,
        QuranAyahEntity::class,
        DuaCollectionEntity::class,
        DuaCollectionCrossRef::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class AdaptiveDuaDatabase : RoomDatabase() {
    abstract fun duaDao(): DuaDao
    abstract fun feedbackDao(): FeedbackDao
    abstract fun backgroundDao(): BackgroundDao
    abstract fun usageAndSyncDao(): UsageAndSyncDao
    abstract fun aiSearchCacheDao(): AiSearchCacheDao
    abstract fun userMemoryDao(): UserMemoryDao
    abstract fun aiChatDao(): AiChatDao
    abstract fun agentActionLogDao(): AgentActionLogDao
    abstract fun quranDao(): QuranDao
    abstract fun collectionDao(): CollectionDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE duas ADD COLUMN verificationStatus TEXT NOT NULL DEFAULT 'VERIFIED'")
                db.execSQL("ALTER TABLE duas ADD COLUMN sourceType TEXT NOT NULL DEFAULT 'SEED'")
                db.execSQL("ALTER TABLE duas ADD COLUMN sourceAttribution TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN contentHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duas_category ON duas(category)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duas_contentHash ON duas(contentHash)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS backgrounds (
                        id TEXT NOT NULL PRIMARY KEY,
                        title TEXT NOT NULL,
                        type TEXT NOT NULL,
                        drawableName TEXT,
                        imageUrl TEXT,
                        localCachePath TEXT,
                        gradientStartHex INTEGER,
                        gradientEndHex INTEGER,
                        solidColorHex INTEGER,
                        categoryTags TEXT NOT NULL,
                        attribution TEXT NOT NULL,
                        licenseInfo TEXT NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        isLockedManual INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS usage_events (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        eventType TEXT NOT NULL,
                        duaId TEXT,
                        category TEXT NOT NULL,
                        timeSlot TEXT NOT NULL,
                        timestamp INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_usage_events_timestamp ON usage_events(timestamp)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_usage_events_category ON usage_events(category)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dua_sync_sources (
                        url TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        lastSyncedAt INTEGER NOT NULL,
                        importedCount INTEGER NOT NULL,
                        lastStatus TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE duas ADD COLUMN transliteration TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN translationStatus TEXT NOT NULL DEFAULT 'BENGALI_APPROVED'")
                db.execSQL("ALTER TABLE duas ADD COLUMN remoteId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN providerUpdatedAt INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE dua_sync_sources ADD COLUMN catalogChecksum TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE dua_sync_sources ADD COLUMN providerTotalCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ummah_categories (
                        slug TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        duaCount INTEGER NOT NULL,
                        syncedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE duas ADD COLUMN aiBengaliTranslation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN aiEnglishTranslation TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN aiTranslationModel TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE duas ADD COLUMN searchBlob TEXT NOT NULL DEFAULT ''")
                db.query(
                    """
                    SELECT id, titleBn, titleEn, arabicText, bengaliPronunciation,
                           transliteration, bengaliMeaning, englishTranslation,
                           aiBengaliTranslation, aiEnglishTranslation, sourceReference, category
                    FROM duas
                    """.trimIndent(),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0) ?: continue
                        val blob = DuaEntity.buildSearchBlob(
                            titleBn = cursor.getString(1).orEmpty(),
                            titleEn = cursor.getString(2).orEmpty(),
                            arabicText = cursor.getString(3).orEmpty(),
                            bengaliPronunciation = cursor.getString(4).orEmpty(),
                            transliteration = cursor.getString(5).orEmpty(),
                            bengaliMeaning = cursor.getString(6).orEmpty(),
                            englishTranslation = cursor.getString(7).orEmpty(),
                            aiBengaliTranslation = cursor.getString(8).orEmpty(),
                            aiEnglishTranslation = cursor.getString(9).orEmpty(),
                            sourceReference = cursor.getString(10).orEmpty(),
                            category = cursor.getString(11).orEmpty(),
                        )
                        db.execSQL(
                            "UPDATE duas SET searchBlob = ? WHERE id = ?",
                            arrayOf(blob, id),
                        )
                    }
                }
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_search_cache (
                        queryKey TEXT NOT NULL PRIMARY KEY,
                        resultsJson TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS user_memory (
                        id TEXT NOT NULL PRIMARY KEY,
                        type TEXT NOT NULL,
                        text TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        source TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_memory_type ON user_memory(type)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_user_memory_createdAt ON user_memory(createdAt)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS ai_chat_messages (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        role TEXT NOT NULL,
                        content TEXT NOT NULL,
                        appliedActionsJson TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_ai_chat_messages_createdAt ON ai_chat_messages(createdAt)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agent_action_log (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        actionType TEXT NOT NULL,
                        summaryBn TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        undoJson TEXT NOT NULL,
                        isUndone INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_agent_action_log_createdAt ON agent_action_log(createdAt)")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE duas ADD COLUMN quranRef TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN audioUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN audioSource TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE duas ADD COLUMN sourceName TEXT NOT NULL DEFAULT ''")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duas_quranRef ON duas(quranRef)")

                // Backfill SHA-256 contentHash and seed sourceName for existing rows
                db.query(
                    "SELECT id, arabicText, sourceReference, sourceAttribution, quranRef FROM duas",
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0) ?: continue
                        val arabic = cursor.getString(1).orEmpty()
                        val ref = cursor.getString(2).orEmpty()
                        val attribution = cursor.getString(3).orEmpty()
                        val existingQuranRef = cursor.getString(4).orEmpty()
                        val sha256 = DuaEntity.computeContentHash(arabic, ref)
                        val inferredQuranRef = existingQuranRef.ifBlank {
                            if (id == "baqarah_201_rabbana") "2:201" else ""
                        }
                        val sourceName = attribution.ifBlank { "Verified Seed" }
                        db.execSQL(
                            "UPDATE duas SET contentHash = ?, quranRef = ?, sourceName = ? WHERE id = ?",
                            arrayOf(sha256, inferredQuranRef, sourceName, id),
                        )
                    }
                }
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS quran_surah (
                        number INTEGER NOT NULL PRIMARY KEY,
                        arabicName TEXT NOT NULL,
                        bengaliName TEXT NOT NULL,
                        englishName TEXT NOT NULL,
                        englishNameTranslation TEXT NOT NULL,
                        ayahCount INTEGER NOT NULL,
                        revelationType TEXT NOT NULL,
                        startJuz INTEGER NOT NULL,
                        isDownloaded INTEGER NOT NULL,
                        downloadedAt INTEGER NOT NULL,
                        audioDownloaded INTEGER NOT NULL,
                        searchBlob TEXT NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quran_surah_startJuz ON quran_surah(startJuz)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quran_surah_revelationType ON quran_surah(revelationType)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS quran_ayah (
                        surahNumber INTEGER NOT NULL,
                        ayahNumber INTEGER NOT NULL,
                        globalNumber INTEGER NOT NULL,
                        arabicText TEXT NOT NULL,
                        bengaliText TEXT NOT NULL,
                        englishText TEXT NOT NULL,
                        juz INTEGER NOT NULL,
                        page INTEGER NOT NULL,
                        audioUrl TEXT NOT NULL,
                        isBookmarked INTEGER NOT NULL,
                        sourceName TEXT NOT NULL,
                        PRIMARY KEY(surahNumber, ayahNumber)
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quran_ayah_surahNumber ON quran_ayah(surahNumber)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quran_ayah_juz ON quran_ayah(juz)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quran_ayah_page ON quran_ayah(page)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_quran_ayah_isBookmarked ON quran_ayah(isBookmarked)")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE duas ADD COLUMN audioType TEXT NOT NULL DEFAULT 'AI_TTS'")
                db.execSQL(
                    """
                    UPDATE duas SET audioType = CASE
                        WHEN TRIM(audioUrl) LIKE 'https://%' OR TRIM(audioUrl) LIKE 'http://%' THEN 'REAL'
                        WHEN TRIM(arabicText) != '' THEN 'AI_TTS'
                        ELSE 'NONE'
                    END
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duas_audioType ON duas(audioType)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duas_isVerified ON duas(isVerified)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duas_isFavorite ON duas(isFavorite)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_duas_verificationStatus ON duas(verificationStatus)")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dua_collections (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS dua_collection_items (
                        collectionId TEXT NOT NULL,
                        duaId TEXT NOT NULL,
                        addedAt INTEGER NOT NULL,
                        PRIMARY KEY(collectionId, duaId),
                        FOREIGN KEY(collectionId) REFERENCES dua_collections(id) ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_dua_collection_items_collectionId ON dua_collection_items(collectionId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_dua_collection_items_duaId ON dua_collection_items(duaId)")
            }
        }

        @Volatile
        private var INSTANCE: AdaptiveDuaDatabase? = null

        fun getInstance(context: Context): AdaptiveDuaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AdaptiveDuaDatabase::class.java,
                    "adaptive_dua.db",
                )
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
