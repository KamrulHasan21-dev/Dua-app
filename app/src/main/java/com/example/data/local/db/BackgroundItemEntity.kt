package com.example.data.local.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

object DynamicBgType {
    const val BUILT_IN_SCENIC = "BUILT_IN_SCENIC"
    const val GRADIENT = "GRADIENT"
    const val SOLID = "SOLID"
    const val ONLINE_IMPORTED = "ONLINE_IMPORTED"
    const val USER_PHOTO = "USER_PHOTO"
}

@Serializable
@Entity(tableName = "backgrounds")
data class BackgroundItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val type: String,
    val drawableName: String? = null,
    val imageUrl: String? = null,
    val localCachePath: String? = null,
    val gradientStartHex: Long? = null,
    val gradientEndHex: Long? = null,
    val solidColorHex: Long? = null,
    val categoryTags: String = "",
    val attribution: String = "Bundled Asset",
    val licenseInfo: String = "App License",
    val isFavorite: Boolean = false,
    val isLockedManual: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    fun tagSet(): Set<String> =
        categoryTags.split(',')
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .toSet()
}
