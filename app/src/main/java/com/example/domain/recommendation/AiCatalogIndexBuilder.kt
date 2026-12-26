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

    private val SYNONYM_GROUPS: List<Set<String>> = listOf(
        setOf("pora", "porar", "porashona", "poda", "পড়া", "পড়ার", "পড়াশোনা", "পড়া", "শিক্ষা", "জ্ঞান", "পরীক্ষা", "exam", "study", "knowledge", "ilm", "ইলম", "learning", "read", "reading"),
        setOf("suror", "surur", "shuru", "shurur", "ager", "age", "আগের", "আগে", "শুরু", "শুরুর", "before", "start", "starting"),
        setOf("ghum", "ghumanor", "ghumer", "ঘুম", "ঘুমানোর", "ঘুমের", "sleep", "sleeping", "night", "rat", "রাত"),
        setOf("khawa", "khawar", "khabar", "খাবার", "খাওয়ার", "খাওয়া", "eat", "eating", "meal", "food"),
        setOf("safar", "sofor", "bhromon", "সফর", "ভ্রমণ", "travel", "journey"),
        setOf("masjid", "mosque", "মসজিদ", "নামাজ", "namaj", "namaz", "prayer", "salat", "salah"),
        setOf("shanti", "monti", "mon", "chinta", "কষ্ট", "চিন্তা", "অশান্তি", "শান্তি", "মন", "anxiety", "stress", "peace", "distress"),
        setOf("rizik", "rizq", "রিজিক", "জীবিকা", "sustenance", "provision", "barkat", "বরকত"),
        setOf("maa", "baba", "pita", "mata", "paribar", "পরিবার", "পিতা", "মাতা", "parents", "family"),
        setOf("rog", "susthota", "osukh", "রোগ", "সুস্থতা", "অসুখ", "healing", "sick", "illness", "health"),
        setOf("sokal", "morning", "সকাল", "সকালের"),
        setOf("sondha", "evening", "সন্ধ্যা", "বিকাল"),
        setOf("tawba", "toba", "khoma", "ক্ষমা", "তওবা", "forgiveness", "istighfar"),
        setOf("durud", "durood", "darood", "dorud", "salawat", "salat", "দরুদ", "দুরুদ", "দরূদ", "সালাওয়াত", "ইব্রাহিম", "ibrahim", "ibrahimi", "prophet", "নবী", "সাল্লাল্লাহু"),
        setOf("khatam", "khotom", "sesh", "শেষ", "খতম", "completing", "complete", "finish"),
    )

    internal fun expandTokens(tokens: Set<String>): Set<String> {
        if (tokens.isEmpty()) return emptySet()
        val expanded = LinkedHashSet<String>(tokens)
        for (tok in tokens) {
            for (group in SYNONYM_GROUPS) {
                if (tok in group) {
                    expanded.addAll(group)
                }
            }
        }
        return expanded
    }

    private fun tokenize(raw: String): Set<String> {
        val base = raw.lowercase()
            .split(Regex("[\\s,.;:/\\-()]+"))
            .map { it.trim() }
            .filter { it.length >= 2 }
            .toSet()
        return expandTokens(base)
    }
}
