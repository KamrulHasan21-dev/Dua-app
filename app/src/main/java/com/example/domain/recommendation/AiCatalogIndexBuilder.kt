package com.example.domain.recommendation

import com.example.data.local.db.DuaEntity
import com.example.data.remote.AiCatalogIndexItem

/**
 * Builds a compact catalog index for AI Search:
 * - Includes ONLY id, titleBn, titleEn, category, and 3-6 keywords (NO full Arabic or meaning texts).
 * - If verified catalog exceeds 150 items, pre-filters top 100 by local token/category score.
 */
object AiCatalogIndexBuilder {
    const val MAX_DIRECT_ITEMS = 150
    const val PREFILTER_TOP_COUNT = 100

    fun build(
        verifiedDuas: List<DuaEntity>,
        query: String,
    ): List<AiCatalogIndexItem> {
        val verifiedOnly = verifiedDuas.filter { it.isEffectivelyVerified }
        if (verifiedOnly.isEmpty()) return emptyList()

        val selected = if (verifiedOnly.size <= MAX_DIRECT_ITEMS) {
            verifiedOnly
        } else {
            val tokens = tokenize(query)
            verifiedOnly
                .map { dua -> dua to localRelevanceScore(dua, tokens) }
                .sortedWith(compareByDescending<Pair<DuaEntity, Int>> { it.second }.thenBy { it.first.titleEn })
                .take(PREFILTER_TOP_COUNT)
                .map { it.first }
        }

        return selected.map { dua ->
            AiCatalogIndexItem(
                id = dua.id,
                titleBn = dua.titleBn.take(50),
                titleEn = dua.titleEn.take(50),
                category = dua.category.take(30),
                keywords = extractKeywords(dua),
            )
        }
    }

    internal fun extractKeywords(dua: DuaEntity): List<String> {
        val result = linkedSetOf<String>()
        dua.contextTags.split(',', ';', ' ')
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 }
            .forEach { result.add(it) }

        tokenize(dua.category).forEach { result.add(it) }
        tokenize(dua.titleEn).forEach { result.add(it) }
        tokenize(dua.titleBn).forEach { result.add(it) }

        if (result.size < 3) {
            tokenize(dua.englishTranslation).take(4).forEach { result.add(it) }
        }
        return result.take(6)
    }

    internal fun localRelevanceScore(dua: DuaEntity, queryTokens: Set<String>): Int {
        if (queryTokens.isEmpty()) return 0
        val titleBn = dua.titleBn.lowercase()
        val titleEn = dua.titleEn.lowercase()
        val cat = dua.category.lowercase()
        val tags = dua.contextTags.lowercase()
        val blob = dua.searchBlob.lowercase()
        var score = 0
        for (tok in queryTokens) {
            if (titleBn.contains(tok) || titleEn.contains(tok)) score += 6
            if (cat.contains(tok)) score += 4
            if (tags.contains(tok)) score += 4
            if (blob.contains(tok)) score += 2
        }
        if (dua.isFavorite) score += 1
        return score
    }

    private fun tokenize(raw: String): Set<String> =
        raw.lowercase()
            .split(Regex("[\\s,.;:/\\-()]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
}
