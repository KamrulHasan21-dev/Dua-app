package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DuaEntity::class,
        FeedbackEntity::class,
        RecommendationHistoryEntity::class,
        PreferenceProfileEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AdaptiveDuaDatabase : RoomDatabase() {
    abstract fun duaDao(): DuaDao
    abstract fun feedbackDao(): FeedbackDao

    companion object {
        @Volatile
        private var INSTANCE: AdaptiveDuaDatabase? = null

        fun getInstance(context: Context): AdaptiveDuaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AdaptiveDuaDatabase::class.java,
                    "adaptive_dua.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
