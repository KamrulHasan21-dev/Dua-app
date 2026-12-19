package com.example.data.repository

import com.example.data.local.db.DuaEntity
import com.example.data.local.db.UserMemoryDao
import com.example.data.local.db.UserMemoryEntity
import com.example.data.local.db.UserMemorySource
import com.example.data.local.db.UserMemoryType
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Pure local scoring helper driven by user_memory rows (zero network / zero AI calls).
 * Used by WidgetUpdateWorker rotation picker and RecommendationEngine.
 */
object UserMemoryScorer {
    data class MemoryScoreResult(
        val delta: Double,
        val stronglyDisliked: Boolean,
        val matchedReasons: List<String>,
    )

    fun scoreDua(dua: DuaEntity, memories: List<UserMemoryEntity>): MemoryScoreResult {
        if (memories.isEmpty()) return MemoryScoreResult(0.0, false, emptyList())
        val haystack = buildString {
            append(dua.titleBn.lowercase()).append(' ')
            append(dua.titleEn.lowercase()).append(' ')
            append(dua.category.lowercase()).append(' ')
            append(dua.contextTags.lowercase()).append(' ')
            append(dua.bengaliMeaning.lowercase()).append(' ')
            append(dua.englishTranslation.lowercase())
        }
        var delta = 0.0
        var stronglyDisliked = false
        val reasons = mutableListOf<String>()

        for (mem in memories) {
            val tokens = mem.text.lowercase()
                .split(Regex("[\\s,.;:/()]+"))
                .map { it.trim() }
                .filter { it.length >= 2 }
            if (tokens.isEmpty()) continue
            val matched = tokens.any { tok -> haystack.contains(tok) }
            if (!matched) continue

            when (mem.type) {
                UserMemoryType.LIKE -> {
                    delta += 1.6
                    reasons.add("আপনার পছন্দ")
                }
                UserMemoryType.TOPIC -> {
                    delta += 1.3
                    reasons.add("আগ্রহের বিষয়")
                }
                UserMemoryType.ROUTINE -> {
                    delta += 0.9
                    reasons.add("আপনার রুটিন")
                }
                UserMemoryType.DISLIKE -> {
                    delta -= 6.0
                    stronglyDisliked = true
                }
                UserMemoryType.STYLE -> {
                    // Style preferences inform chat tone rather than filtering dua texts directly
                }
            }
        }
        return MemoryScoreResult(
            delta = delta,
            stronglyDisliked = stronglyDisliked,
            matchedReasons = reasons.distinct(),
        )
    }

    fun formatForPrompt(memories: List<UserMemoryEntity>, maxItems: Int = 20): List<String> =
        memories.take(maxItems).map { "[${it.type}] ${it.text}" }
}

class AiMemoryRepository(
    private val userMemoryDao: UserMemoryDao,
) {
    val memories: Flow<List<UserMemoryEntity>> = userMemoryDao.observeAll()

    suspend fun getAllMemories(): List<UserMemoryEntity> = userMemoryDao.getAll()

    suspend fun getPromptLines(maxItems: Int = 20): List<String> =
        UserMemoryScorer.formatForPrompt(userMemoryDao.getAll(), maxItems)

    suspend fun addMemory(
        type: String,
        text: String,
        source: String = UserMemorySource.CHAT,
        explicitId: String? = null,
    ): UserMemoryEntity? {
        val cleanType = UserMemoryType.normalize(type) ?: return null
        val cleanText = text.trim().take(160)
        if (cleanText.isBlank()) return null

        val existing = userMemoryDao.getAll()
        val dup = existing.firstOrNull {
            it.type == cleanType && it.text.equals(cleanText, ignoreCase = true)
        }
        if (dup != null && explicitId == null) return dup

        val entity = UserMemoryEntity(
            id = explicitId ?: "mem_${UUID.randomUUID().toString().take(12)}",
            type = cleanType,
            text = cleanText,
            createdAt = System.currentTimeMillis(),
            source = source,
        )
        userMemoryDao.upsert(entity)
        return entity
    }

    suspend fun updateMemory(id: String, type: String, text: String): Boolean {
        val cleanType = UserMemoryType.normalize(type) ?: return false
        val cleanText = text.trim().take(160)
        if (cleanText.isBlank()) return false
        userMemoryDao.update(id = id, type = cleanType, text = cleanText)
        return true
    }

    suspend fun removeById(id: String) {
        userMemoryDao.deleteById(id)
    }

    suspend fun removeByText(text: String, type: String? = null) {
        val cleanText = text.trim()
        if (cleanText.isBlank()) return
        userMemoryDao.deleteByText(cleanText, UserMemoryType.normalize(type))
    }

    suspend fun clearAll() {
        userMemoryDao.clearAll()
    }

    suspend fun recordFeedbackLike(dua: DuaEntity) {
        val label = "${dua.titleBn} (${dua.category})".take(120)
        userMemoryDao.deleteById("fb_dislike_${dua.id}")
        addMemory(
            type = UserMemoryType.LIKE,
            text = label,
            source = UserMemorySource.FEEDBACK,
            explicitId = "fb_like_${dua.id}",
        )
    }

    suspend fun recordFeedbackDislike(dua: DuaEntity) {
        val label = "${dua.titleBn} (${dua.category})".take(120)
        userMemoryDao.deleteById("fb_like_${dua.id}")
        addMemory(
            type = UserMemoryType.DISLIKE,
            text = label,
            source = UserMemorySource.FEEDBACK,
            explicitId = "fb_dislike_${dua.id}",
        )
    }

    suspend fun recordFeedbackFavorite(dua: DuaEntity, isFavorite: Boolean) {
        val id = "fb_fav_${dua.id}"
        if (isFavorite) {
            addMemory(
                type = UserMemoryType.TOPIC,
                text = "${dua.category}: ${dua.titleBn}".take(120),
                source = UserMemorySource.FEEDBACK,
                explicitId = id,
            )
        } else {
            userMemoryDao.deleteById(id)
        }
    }
}
