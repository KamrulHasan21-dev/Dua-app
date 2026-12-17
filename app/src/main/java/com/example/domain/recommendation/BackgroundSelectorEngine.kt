package com.example.domain.recommendation

import com.example.data.local.db.BackgroundItemEntity
import com.example.data.local.db.DuaEntity
import com.example.data.local.prefs.BackgroundUpdateMode
import com.example.domain.model.ContextTimeSlot
import kotlin.random.Random

/**
 * Selects an optimal background according to the Dua's meaning, category, context tags,
 * current time slot, favorites, and manual lock overrides without any fixed asset limit.
 */
class BackgroundSelectorEngine {

    fun selectBackground(
        catalog: List<BackgroundItemEntity>,
        dua: DuaEntity?,
        timeSlot: ContextTimeSlot,
        mode: BackgroundUpdateMode,
        preferredCategoryFilter: String = "",
        excludeBackgroundId: String? = null,
        contextKeywords: Set<String> = emptySet(),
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

        // Meaning, category, and context token extraction
        val semanticTokens = buildSet {
            dua?.let { d ->
                addAll(d.tagSet())
                add(d.category.lowercase())
                val meaningText = "${d.titleEn} ${d.englishTranslation} ${d.bengaliMeaning}".lowercase()
                meaningText.split(Regex("[\\s,.;:!?()]+"))
                    .filter { it.length >= 4 }
                    .forEach { add(it) }
            }
            contextKeywords.forEach { add(it.lowercase()) }
            add(timeSlot.tag)
        }

        val scored = catalog.map { bg ->
            var score = 0.0
            val bgTags = bg.tagSet()
            val overlap = semanticTokens.count { token ->
                bgTags.any { it.contains(token) || token.contains(it) }
            }
            score += overlap * 2.1
            if (bg.isFavorite) score += 0.8
            if (bg.id == excludeBackgroundId && catalog.size > 1) score -= 1.0
            bg to (score + random.nextDouble() * 0.20)
        }

        return scored.maxByOrNull { it.second }?.first ?: catalog.first()
    }
}
