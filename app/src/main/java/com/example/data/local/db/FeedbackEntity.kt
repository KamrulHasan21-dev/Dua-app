package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "feedback_events",
    indices = [Index(value = ["duaId"]), Index(value = ["timestamp"])],
)
data class FeedbackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val duaId: String,
    val actionType: String,
    val timeSlot: String,
    val timestamp: Long = System.currentTimeMillis(),
)

object FeedbackActionType {
    const val LIKE = "LIKE"
    const val DISLIKE = "DISLIKE"
    const val FAVORITE = "FAVORITE"
    const val UNFAVORITE = "UNFAVORITE"
    const val SKIP = "SKIP"
}
