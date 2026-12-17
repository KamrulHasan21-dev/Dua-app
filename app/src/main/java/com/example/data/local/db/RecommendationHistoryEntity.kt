package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "recommendation_history",
    indices = [Index(value = ["duaId"]), Index(value = ["timestamp"])],
)
data class RecommendationHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val duaId: String,
    val timeSlot: String,
    val source: String,
    val reason: String,
    val timestamp: Long = System.currentTimeMillis(),
)

object RecommendationSource {
    const val LOCAL = "LOCAL"
    const val AI = "AI"
    const val MANUAL = "MANUAL"
    const val BEDTIME = "BEDTIME"
}
