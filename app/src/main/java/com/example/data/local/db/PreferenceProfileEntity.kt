package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "preference_profile")
data class PreferenceProfileEntity(
    @PrimaryKey val category: String,
    val score: Double = 0.0,
    val likeCount: Int = 0,
    val dislikeCount: Int = 0,
    val lastUpdated: Long = System.currentTimeMillis(),
)
