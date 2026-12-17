package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "duas")
data class DuaEntity(
    @PrimaryKey val id: String,
    val titleBn: String,
    val titleEn: String,
    val arabicText: String,
    val bengaliPronunciation: String,
    val bengaliMeaning: String,
    val englishTranslation: String,
    val sourceReference: String,
    val category: String,
    val contextTags: String,
    val isVerified: Boolean,
    val verificationNote: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun tagSet(): Set<String> =
        contextTags.split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
}
