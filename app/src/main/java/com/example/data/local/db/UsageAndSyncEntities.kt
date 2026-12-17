package com.example.data.local.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "usage_events",
    indices = [Index(value = ["timestamp"]), Index(value = ["category"])],
)
data class AppUsageEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventType: String,
    val duaId: String? = null,
    val category: String = "",
    val timeSlot: String = "",
    val timestamp: Long = System.currentTimeMillis(),
)

object UsageEventType {
    const val OPEN_APP = "OPEN_APP"
    const val VIEW_DUA_DETAIL = "VIEW_DUA_DETAIL"
    const val FILTER_CATEGORY = "FILTER_CATEGORY"
    const val MANUAL_REFRESH = "MANUAL_REFRESH"
    const val PIN_WIDGET_DUA = "PIN_WIDGET_DUA"
    const val SEARCH_QUERY = "SEARCH_QUERY"
}

@Serializable
@Entity(tableName = "dua_sync_sources")
data class DuaSyncSourceEntity(
    @PrimaryKey val url: String,
    val name: String,
    val lastSyncedAt: Long = 0L,
    val importedCount: Int = 0,
    val lastStatus: String = "",
    val catalogChecksum: String = "",
    val providerTotalCount: Int = 0,
)

@Serializable
@Entity(tableName = "ummah_categories")
data class DuaCategoryEntity(
    @PrimaryKey val slug: String,
    val name: String,
    val duaCount: Int = 0,
    val syncedAt: Long = System.currentTimeMillis(),
)
