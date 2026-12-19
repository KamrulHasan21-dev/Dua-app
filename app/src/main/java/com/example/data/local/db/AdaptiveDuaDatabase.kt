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
    ],
    version = 5,
    exportSchema = false,
)
abstract class AdaptiveDuaDatabase : RoomDatabase() {
    abstract fun duaDao(): DuaDao
    abstract fun feedbackDao(): FeedbackDao
    abstract fun backgroundDao(): BackgroundDao
    abstract fun usageAndSyncDao(): UsageAndSyncDao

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

        @Volatile
        private var INSTANCE: AdaptiveDuaDatabase? = null

        fun getInstance(context: Context): AdaptiveDuaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AdaptiveDuaDatabase::class.java,
                    "adaptive_dua.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
