package com.example.domain.recommendation

import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.domain.model.ContextTimeSlot
import kotlin.random.Random

/**
 * Selects an optimal background from an unlimited catalog of built-in, gradient,
 * locally cached, and online-imported backgrounds while honoring manual locks.
 */
class BackgroundSelectorEngine {

    fun selectBackground(
        catalog: List<BackgroundItemEntity>,
        dua: DuaEntity?,
        timeSlot: ContextTimeSlot,
        mode: BackgroundUpdateMode,
        preferredCategoryFilter: String = "",
        excludeBackgroundId: String? = null,
        random: Random = Random.Default,
    ): BackgroundItemEntity? {
        if (catalog.isEmpty()) return null

        // Manual lock always overrides automatic decisions
        val locked = catalog.firstOrNull { it.isLockedManual }
        if (locked != null) return locked
        if (mode == BackgroundUpdateMode.MANUAL) {
            return catalog.firstOrNull { it.id == excludeBackgroundId } ?: catalog.first()
        }

        if (mode == BackgroundUpdateMode.RANDOM) {
            val pool = catalog.filter { it.id != excludeBackgroundId }.ifEmpty { catalog }
            return pool[random.nextInt(pool.size)]
        }

        if (mode == BackgroundUpdateMode.CATEGORY_BASED && preferredCategoryFilter.isNotBlank()) {
            val filterLower = preferredCategoryFilter.lowercase()
            val matched = catalog.filter { bg ->
                bg.categoryTags.lowercase().contains(filterLower) ||
                    bg.title.lowercase().contains(filterLower)
            }
            if (matched.isNotEmpty()) {
                val pool = matched.filter { it.id != excludeBackgroundId }.ifEmpty { matched }
                return pool[random.nextInt(pool.size)]
            }
        }

        // AI / Context-aware scoring based on Dua tags, category, time slot, and favorites
        val duaTokens = buildSet {
            dua?.let {
                addAll(it.tagSet())
                add(it.category.lowercase())
            }
            add(timeSlot.tag)
        }

        val scored = catalog.map { bg ->
            var score = 0.0
            val bgTags = bg.tagSet()
            val overlap = duaTokens.count { token ->
                bgTags.any { it.contains(token) || token.contains(it) }
            }
            score += overlap * 2.2
            if (bg.isFavorite) score += 0.8
            if (bg.id == excludeBackgroundId && catalog.size > 1) score -= 1.2
            bg to (score + random.nextDouble() * 0.25)
        }

        return scored.maxByOrNull { it.second }?.first ?: catalog.first()
    }
}
