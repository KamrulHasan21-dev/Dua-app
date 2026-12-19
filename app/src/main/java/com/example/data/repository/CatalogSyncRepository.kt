package com.example.data.repository

import com.example.data.local.db.DuaDao
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.local.db.DuaTranslationStatus
import com.example.data.local.db.DuaVerificationStatus
import com.example.data.local.db.UsageAndSyncDao
import com.example.data.remote.sources.AlQuranCloudDuaSource
import com.example.data.remote.sources.DuaDto
import com.example.data.remote.sources.DuaSource
import com.example.data.remote.sources.HisnAlMuslimDuaSource
import com.example.data.remote.sources.QuranComDuaSource
import com.example.data.remote.sources.QuranDuaRefItem
import com.example.data.remote.sources.UmmahApiDuaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class CatalogCoverageReport(
    val totalDuas: Int = 0,
    val verifiedDuas: Int = 0,
    val unverifiedDuas: Int = 0,
    val quranicDuasCount: Int = 0,
    val withAudioCount: Int = 0,
    val withoutAudioCount: Int = 0,
    val hisnChaptersCovered: Int = 0,
) {
    companion object {
        private val HISN_CHAPTER_REGEX = Regex("^hisn:(\\d+):")

        fun compute(duas: List<DuaEntity>): CatalogCoverageReport {
            val total = duas.size
            val verified = duas.count { it.isEffectivelyVerified }
            val quranic = duas.count { it.quranRef.isNotBlank() }
            val withAudio = duas.count { it.audioUrl.isNotBlank() }
            val hisnChapters = duas.mapNotNull { dua ->
                HISN_CHAPTER_REGEX.find(dua.id)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: HISN_CHAPTER_REGEX.find(dua.remoteId)?.groupValues?.getOrNull(1)?.toIntOrNull()
            }.toSet().size

            return CatalogCoverageReport(
                totalDuas = total,
                verifiedDuas = verified,
                unverifiedDuas = total - verified,
                quranicDuasCount = quranic,
                withAudioCount = withAudio,
                withoutAudioCount = total - withAudio,
                hisnChaptersCovered = hisnChapters,
            )
        }
    }
}

data class SourceSyncResult(
    val sourceKey: String,
    val sourceName: String,
    val fetchedCount: Int,
    val addedCount: Int,
    val mergedCount: Int,
    val errorMessage: String? = null,
)

data class MultiSourceSyncSummary(
    val results: List<SourceSyncResult>,
    val totalAdded: Int,
    val totalMerged: Int,
    val coverage: CatalogCoverageReport,
)

/**
 * Pure, deterministic upsert-only merge engine combining multi-source DuaDto records
 * into existing Room DuaEntity rows without ever deleting records or overwriting user fields.
 */
object DuaMergeEngine {

    data class MergeBatchResult(
        val toUpsert: List<DuaEntity>,
        val addedCount: Int,
        val mergedCount: Int,
    )

    fun stableKeyForEntity(entity: DuaEntity): String = when {
        entity.quranRef.isNotBlank() -> entity.quranRef.trim()
        entity.remoteId.startsWith("hisn:") -> entity.remoteId.trim()
        entity.id.startsWith("hisn:") -> entity.id.trim()
        else -> ""
    }

    fun stableKeyForDto(dto: DuaDto): String = when {
        dto.quranRef.isNotBlank() -> dto.quranRef.trim()
        dto.stableKey.startsWith("hisn:") -> dto.stableKey.trim()
        dto.stableKey.isNotBlank() -> dto.stableKey.trim()
        else -> ""
    }

    fun canonicalIdForDto(dto: DuaDto): String = when {
        dto.quranRef.isNotBlank() -> "quran_${dto.quranRef.replace(':', '_')}"
        dto.stableKey.startsWith("hisn:") -> dto.stableKey.replace(':', '_')
        dto.sourceType == DuaSourceType.UMMAH_API && dto.remoteId.isNotBlank() -> "ummah_${dto.remoteId}"
        dto.stableKey.isNotBlank() -> dto.stableKey.replace(Regex("[^a-zA-Z0-9_]+"), "_")
        else -> "dua_${DuaEntity.computeContentHash(dto.arabicText, dto.sourceReference).take(12)}"
    }

    private fun arabicPriority(sourceType: String): Int = when (sourceType) {
        DuaSourceType.AL_QURAN_CLOUD -> 4
        DuaSourceType.QURAN_COM -> 3
        DuaSourceType.SEED -> 3
        DuaSourceType.HISN_AL_MUSLIM -> 2
        DuaSourceType.UMMAH_API -> 1
        else -> 0
    }

    private fun audioPriority(sourceType: String): Int = when (sourceType) {
        DuaSourceType.AL_QURAN_CLOUD -> 3
        DuaSourceType.QURAN_COM -> 2
        DuaSourceType.HISN_AL_MUSLIM -> 1
        else -> 0
    }

    private fun bengaliPriority(sourceType: String): Int = when (sourceType) {
        DuaSourceType.SEED -> 4
        DuaSourceType.AL_QURAN_CLOUD -> 3
        DuaSourceType.QURAN_COM -> 2
        DuaSourceType.HISN_AL_MUSLIM -> 1
        else -> 0
    }

    fun mergeBatch(
        existing: List<DuaEntity>,
        incoming: List<DuaDto>,
        nowMs: Long = System.currentTimeMillis(),
    ): MergeBatchResult {
        if (incoming.isEmpty()) return MergeBatchResult(emptyList(), 0, 0)

        val byId = existing.associateBy { it.id }.toMutableMap()
        val byStableKey = mutableMapOf<String, DuaEntity>()
        val byNormalizedArabic = mutableMapOf<String, DuaEntity>()
        for (entity in existing) {
            val key = stableKeyForEntity(entity)
            if (key.isNotBlank()) byStableKey[key] = entity
            val normAr = DuaEntity.normalizeArabicForDedup(entity.arabicText)
            if (normAr.length >= 10) byNormalizedArabic[normAr] = entity
        }

        val touchedById = linkedMapOf<String, DuaEntity>()
        var added = 0
        var merged = 0

        for (dto in incoming) {
            val cleanArabic = dto.arabicText.trim()
            if (cleanArabic.isBlank()) continue

            val stableKey = stableKeyForDto(dto)
            val candidateId = canonicalIdForDto(dto)
            val normArabic = DuaEntity.normalizeArabicForDedup(cleanArabic)

            val match = byStableKey[stableKey]
                ?: byId[candidateId]
                ?: if (normArabic.length >= 10) byNormalizedArabic[normArabic] else null

            if (match != null) {
                val updated = mergeIntoExisting(match, dto, nowMs)
                if (updated != match) {
                    byId[updated.id] = updated
                    if (stableKey.isNotBlank()) byStableKey[stableKey] = updated
                    val updatedNormAr = DuaEntity.normalizeArabicForDedup(updated.arabicText)
                    if (updatedNormAr.length >= 10) byNormalizedArabic[updatedNormAr] = updated
                    touchedById[updated.id] = updated
                    merged++
                }
            } else {
                val created = dtoToNewEntity(dto, candidateId, nowMs + added)
                byId[created.id] = created
                if (stableKey.isNotBlank()) byStableKey[stableKey] = created
                if (normArabic.length >= 10) byNormalizedArabic[normArabic] = created
                touchedById[created.id] = created
                added++
            }
        }

        return MergeBatchResult(
            toUpsert = touchedById.values.toList(),
            addedCount = added,
            mergedCount = merged,
        )
    }

    fun mergeIntoExisting(
        existing: DuaEntity,
        dto: DuaDto,
        nowMs: Long = System.currentTimeMillis(),
    ): DuaEntity {
        val incomingArabic = dto.arabicText.trim()
        val chosenArabic = when {
            existing.arabicText.isBlank() -> incomingArabic
            incomingArabic.isNotBlank() && arabicPriority(dto.sourceType) > arabicPriority(existing.sourceType) ->
                incomingArabic
            else -> existing.arabicText
        }

        val chosenBn = when {
            dto.bengaliMeaning.isBlank() -> existing.bengaliMeaning
            existing.bengaliMeaning.isBlank() -> dto.bengaliMeaning.trim()
            bengaliPriority(dto.sourceType) > bengaliPriority(existing.sourceType) -> dto.bengaliMeaning.trim()
            else -> existing.bengaliMeaning
        }

        val chosenEn = when {
            existing.englishTranslation.isBlank() && dto.englishTranslation.isNotBlank() ->
                dto.englishTranslation.trim()
            dto.englishTranslation.isNotBlank() &&
                dto.sourceType in setOf(DuaSourceType.AL_QURAN_CLOUD, DuaSourceType.QURAN_COM) &&
                existing.sourceType !in setOf(DuaSourceType.AL_QURAN_CLOUD, DuaSourceType.SEED) ->
                dto.englishTranslation.trim()
            else -> existing.englishTranslation
        }

        val chosenPron = existing.bengaliPronunciation.ifBlank { dto.bengaliPronunciation.trim() }
        val chosenTranslit = existing.transliteration.ifBlank { dto.transliteration.trim() }

        val shouldReplaceAudio = dto.audioUrl.isNotBlank() && (
            existing.audioUrl.isBlank() ||
                audioPriority(dto.sourceType) > audioPriorityFromLabel(existing.audioSource)
            )
        val chosenAudioUrl = if (shouldReplaceAudio) dto.audioUrl.trim() else existing.audioUrl
        val chosenAudioSource = if (shouldReplaceAudio) {
            dto.audioSource.ifBlank { dto.sourceName }
        } else {
            existing.audioSource
        }

        val chosenQuranRef = existing.quranRef.ifBlank { dto.quranRef.trim() }
        val chosenTitleBn = existing.titleBn.ifBlank { dto.titleBn.trim() }.ifBlank { dto.titleEn.trim() }
        val chosenTitleEn = existing.titleEn.ifBlank { dto.titleEn.trim() }.ifBlank { existing.titleBn }
        val chosenRef = existing.sourceReference.ifBlank { dto.sourceReference.trim() }
        val chosenTags = mergeTags(existing.contextTags, dto.contextTags)

        val combinedSourceName = combineSourceNames(
            existing.sourceName.ifBlank { existing.sourceAttribution },
            dto.sourceName,
        )

        val isVerifiedNow = existing.isEffectivelyVerified ||
            (dto.isArabicFromVerifiedApi && dto.sourceType in VERIFIED_API_SOURCES)
        val chosenVerificationStatus = if (isVerifiedNow) {
            DuaVerificationStatus.VERIFIED
        } else {
            existing.verificationStatus
        }

        val chosenTranslationStatus = when {
            chosenBn.isNotBlank() -> DuaTranslationStatus.BENGALI_APPROVED
            chosenEn.isNotBlank() -> DuaTranslationStatus.ENGLISH_ONLY
            else -> existing.translationStatus
        }

        // Preserve user fields verbatim: isFavorite, createdAt, aiBengaliTranslation, aiEnglishTranslation, aiTranslationModel
        return existing.copy(
            titleBn = chosenTitleBn,
            titleEn = chosenTitleEn,
            arabicText = chosenArabic,
            bengaliPronunciation = chosenPron,
            transliteration = chosenTranslit,
            bengaliMeaning = chosenBn,
            englishTranslation = chosenEn,
            sourceReference = chosenRef,
            contextTags = chosenTags,
            isVerified = isVerifiedNow,
            verificationStatus = chosenVerificationStatus,
            verificationNote = existing.verificationNote.ifBlank {
                if (isVerifiedNow) "Source-verified from $combinedSourceName" else "Unverified source"
            },
            sourceAttribution = combinedSourceName,
            sourceName = combinedSourceName,
            translationStatus = chosenTranslationStatus,
            quranRef = chosenQuranRef,
            audioUrl = chosenAudioUrl,
            audioSource = chosenAudioSource,
            audioType = DuaEntity.computeAudioType(chosenAudioUrl, chosenArabic),
            remoteId = existing.remoteId.ifBlank { dto.remoteId },
            contentHash = DuaEntity.computeContentHash(chosenArabic, chosenRef),
            providerUpdatedAt = maxOf(existing.providerUpdatedAt, nowMs),
        ).withRebuiltSearchBlob()
    }

    private fun dtoToNewEntity(dto: DuaDto, id: String, createdAt: Long): DuaEntity {
        val verified = dto.isArabicFromVerifiedApi && dto.sourceType in VERIFIED_API_SOURCES
        val ref = dto.sourceReference.ifBlank {
            if (dto.quranRef.isNotBlank()) "Quran ${dto.quranRef}" else dto.sourceName
        }
        val translationStatus = when {
            dto.bengaliMeaning.isNotBlank() -> DuaTranslationStatus.BENGALI_APPROVED
            dto.englishTranslation.isNotBlank() -> DuaTranslationStatus.ENGLISH_ONLY
            else -> DuaTranslationStatus.UNAVAILABLE
        }
        return DuaEntity(
            id = id,
            titleBn = dto.titleBn.ifBlank { dto.titleEn }.ifBlank { dto.category },
            titleEn = dto.titleEn.ifBlank { dto.titleBn }.ifBlank { dto.category },
            arabicText = dto.arabicText.trim(),
            bengaliPronunciation = dto.bengaliPronunciation.trim(),
            transliteration = dto.transliteration.trim(),
            bengaliMeaning = dto.bengaliMeaning.trim(),
            englishTranslation = dto.englishTranslation.trim(),
            sourceReference = ref,
            category = dto.category.ifBlank { "General" },
            contextTags = dto.contextTags.ifBlank { "general" },
            isVerified = verified,
            verificationStatus = if (verified) DuaVerificationStatus.VERIFIED else DuaVerificationStatus.UNVERIFIED,
            verificationNote = if (verified) {
                "Source-verified from ${dto.sourceName} • $ref"
            } else {
                "Unverified entry (${dto.sourceName})"
            },
            isFavorite = false,
            createdAt = createdAt,
            sourceType = dto.sourceType,
            sourceAttribution = dto.sourceName,
            sourceName = dto.sourceName,
            contentHash = DuaEntity.computeContentHash(dto.arabicText.trim(), ref),
            translationStatus = translationStatus,
            remoteId = dto.remoteId.ifBlank { dto.stableKey },
            providerUpdatedAt = createdAt,
            quranRef = dto.quranRef.trim(),
            audioUrl = dto.audioUrl.trim(),
            audioSource = dto.audioSource.ifBlank { if (dto.audioUrl.isNotBlank()) dto.sourceName else "" },
            audioType = DuaEntity.computeAudioType(dto.audioUrl, dto.arabicText),
        ).withRebuiltSearchBlob()
    }

    private fun audioPriorityFromLabel(label: String): Int = when {
        label.contains("Al Quran Cloud", ignoreCase = true) -> 3
        label.contains("Quran.com", ignoreCase = true) -> 2
        label.contains("Hisn", ignoreCase = true) -> 1
        else -> 0
    }

    private fun combineSourceNames(existing: String, incoming: String): String {
        val parts = linkedSetOf<String>()
        existing.split(",").map { it.trim() }.filter { it.isNotBlank() }.forEach { parts.add(it) }
        if (incoming.isNotBlank()) parts.add(incoming.trim())
        return parts.joinToString(", ")
    }

    private fun mergeTags(existing: String, incoming: String): String {
        val tags = linkedSetOf<String>()
        existing.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.forEach { tags.add(it) }
        incoming.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.forEach { tags.add(it) }
        return tags.joinToString(",")
    }

    val VERIFIED_API_SOURCES = setOf(
        DuaSourceType.AL_QURAN_CLOUD,
        DuaSourceType.QURAN_COM,
        DuaSourceType.HISN_AL_MUSLIM,
        DuaSourceType.UMMAH_API,
    )
}

/**
 * Coordinates independent, failure-tolerant multi-source catalog syncing with upsert-only merging,
 * Quran.com fallback for any missing Quranic refs, per-source status tracking, and coverage reporting.
 */
class CatalogSyncRepository(
    private val duaDao: DuaDao,
    private val usageAndSyncDao: UsageAndSyncDao,
    private val sources: List<DuaSource>,
    private val quranRefs: List<QuranDuaRefItem> = emptyList(),
    private val quranFallbackSource: QuranComDuaSource? = null,
) {
    suspend fun getCoverageReport(): CatalogCoverageReport =
        CatalogCoverageReport.compute(duaDao.getAllCatalogDuas())

    suspend fun getAllSourceStatuses(): List<DuaSyncSourceEntity> =
        usageAndSyncDao.getAllSyncSources()

    suspend fun syncAllSources(nowMs: Long = System.currentTimeMillis()): MultiSourceSyncSummary =
        withContext(Dispatchers.IO) {
            val results = mutableListOf<SourceSyncResult>()
            var totalAdded = 0
            var totalMerged = 0
            val fetchedQuranRefs = mutableSetOf<String>()

            for (source in sources) {
                val res = runSingleSource(source, nowMs, fetchedQuranRefs)
                results.add(res)
                totalAdded += res.addedCount
                totalMerged += res.mergedCount
            }

            // If Al Quran Cloud missed any curated quran_duas.json references and we have a fallback, fetch only the missing ones
            if (quranFallbackSource != null && quranRefs.isNotEmpty() &&
                sources.none { it.sourceKey == quranFallbackSource.sourceKey }
            ) {
                val missing = quranRefs.filter { it.ref !in fetchedQuranRefs }
                if (missing.isNotEmpty()) {
                    val fallbackWrapper = object : DuaSource {
                        override val sourceKey: String = quranFallbackSource.sourceKey
                        override val sourceDisplayName: String = quranFallbackSource.sourceDisplayName
                        override suspend fun fetch(): List<DuaDto> = quranFallbackSource.fetchRefs(missing)
                    }
                    val res = runSingleSource(fallbackWrapper, nowMs, fetchedQuranRefs)
                    results.add(res)
                    totalAdded += res.addedCount
                    totalMerged += res.mergedCount
                }
            }

            val coverage = CatalogCoverageReport.compute(duaDao.getAllCatalogDuas())
            MultiSourceSyncSummary(
                results = results,
                totalAdded = totalAdded,
                totalMerged = totalMerged,
                coverage = coverage,
            )
        }

    private suspend fun runSingleSource(
        source: DuaSource,
        nowMs: Long,
        fetchedQuranRefs: MutableSet<String>,
    ): SourceSyncResult {
        val prev = usageAndSyncDao.getSyncSource(source.sourceKey)
        return try {
            val fetched = source.fetch()
            fetched.forEach { dto ->
                if (dto.quranRef.isNotBlank()) fetchedQuranRefs.add(dto.quranRef)
            }
            val existing = duaDao.getAllCatalogDuas()
            val mergeResult = DuaMergeEngine.mergeBatch(existing, fetched, nowMs)
            if (mergeResult.toUpsert.isNotEmpty()) {
                duaDao.insertAll(mergeResult.toUpsert)
            }
            val statusText = "সিঙ্ক সফল: ${fetched.size} পাওয়া (${mergeResult.addedCount} নতুন, ${mergeResult.mergedCount} মার্জ)"
            usageAndSyncDao.upsertSyncSource(
                DuaSyncSourceEntity(
                    url = source.sourceKey,
                    name = source.sourceDisplayName,
                    lastSyncedAt = nowMs,
                    importedCount = mergeResult.addedCount + mergeResult.mergedCount,
                    lastStatus = statusText,
                    providerTotalCount = fetched.size,
                    catalogChecksum = prev?.catalogChecksum.orEmpty(),
                ),
            )
            SourceSyncResult(
                sourceKey = source.sourceKey,
                sourceName = source.sourceDisplayName,
                fetchedCount = fetched.size,
                addedCount = mergeResult.addedCount,
                mergedCount = mergeResult.mergedCount,
                errorMessage = null,
            )
        } catch (e: Exception) {
            val errMsg = e.message?.take(140)?.ifBlank { "সংযোগ ব্যর্থ" } ?: "সংযোগ ব্যর্থ"
            usageAndSyncDao.upsertSyncSource(
                DuaSyncSourceEntity(
                    url = source.sourceKey,
                    name = source.sourceDisplayName,
                    lastSyncedAt = prev?.lastSyncedAt ?: 0L,
                    importedCount = prev?.importedCount ?: 0,
                    lastStatus = "ত্রুটি: $errMsg",
                    providerTotalCount = prev?.providerTotalCount ?: 0,
                    catalogChecksum = prev?.catalogChecksum.orEmpty(),
                ),
            )
            SourceSyncResult(
                sourceKey = source.sourceKey,
                sourceName = source.sourceDisplayName,
                fetchedCount = 0,
                addedCount = 0,
                mergedCount = 0,
                errorMessage = errMsg,
            )
        }
    }

    companion object {
        val DEFAULT_SOURCE_KEYS_AND_NAMES = listOf(
            AlQuranCloudDuaSource.SOURCE_KEY to AlQuranCloudDuaSource.DISPLAY_NAME,
            QuranComDuaSource.SOURCE_KEY to QuranComDuaSource.DISPLAY_NAME,
            HisnAlMuslimDuaSource.SOURCE_KEY to HisnAlMuslimDuaSource.DISPLAY_NAME,
            UmmahApiDuaSource.SOURCE_KEY to UmmahApiDuaSource.DISPLAY_NAME,
        )
    }
}
