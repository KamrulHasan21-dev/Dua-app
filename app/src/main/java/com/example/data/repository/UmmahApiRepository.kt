package com.example.data.repository

import com.example.data.local.db.DuaCategoryEntity
import com.example.data.local.db.DuaDao
import com.example.data.local.db.DuaEntity
import com.example.data.local.db.DuaSourceType
import com.example.data.local.db.DuaSyncSourceEntity
import com.example.data.local.db.UsageAndSyncDao
import com.example.data.remote.UmmahApiClient
import com.example.data.remote.UmmahApiFetchResult
import com.example.data.remote.UmmahApiParser
import com.example.data.remote.UmmahDuaDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed class UmmahSyncOutcome {
    data class Success(
        val fetchedCount: Int,
        val newlyAddedCount: Int,
        val updatedCount: Int,
        val duplicateSkippedCount: Int,
        val categoriesCount: Int,
        val catalogChecksum: String,
    ) : UmmahSyncOutcome()

    data class SkippedFresh(val lastSyncedAt: Long, val providerTotalCount: Int) : UmmahSyncOutcome()
    data class Error(val message: String, val isRateLimited: Boolean = false) : UmmahSyncOutcome()
}

/**
 * Coordinates offline-first caching, version/checksum tracking, duplicate protection,
 * search caching, and category synchronization with UmmahAPI (https://ummahapi.com).
 */
class UmmahApiRepository(
    private val duaDao: DuaDao,
    private val usageAndSyncDao: UsageAndSyncDao,
    private val client: UmmahApiClient = UmmahApiClient(),
) {
    val syncedCategories: Flow<List<DuaCategoryEntity>> = usageAndSyncDao.observeCategories()

    suspend fun getSyncMetadata(): DuaSyncSourceEntity? =
        usageAndSyncDao.getSyncSource(UMMAH_API_SOURCE_KEY)

    suspend fun syncFullCatalogIfStale(
        staleAfterMs: Long = DEFAULT_STALE_INTERVAL_MS,
    ): UmmahSyncOutcome {
        val existingSource = usageAndSyncDao.getSyncSource(UMMAH_API_SOURCE_KEY)
        val now = System.currentTimeMillis()
        if (existingSource != null &&
            existingSource.providerTotalCount > 0 &&
            (now - existingSource.lastSyncedAt) < staleAfterMs &&
            duaDao.countAll() > existingSource.providerTotalCount / 2
        ) {
            return UmmahSyncOutcome.SkippedFresh(
                lastSyncedAt = existingSource.lastSyncedAt,
                providerTotalCount = existingSource.providerTotalCount,
            )
        }
        return syncFullCatalog(force = false)
    }

    suspend fun syncFullCatalog(force: Boolean = true): UmmahSyncOutcome = withContext(Dispatchers.IO) {
        val categoriesResult = client.fetchCategories()
        val syncedCats = if (categoriesResult is UmmahApiFetchResult.Success) {
            val now = System.currentTimeMillis()
            val entities = categoriesResult.value.map { UmmahApiParser.toCategoryEntity(it, now) }
            if (entities.isNotEmpty()) {
                usageAndSyncDao.upsertCategories(entities)
            }
            entities
        } else {
            usageAndSyncDao.getAllSyncedCategories()
        }

        val duasResult = client.fetchAllDuas()
        if (duasResult is UmmahApiFetchResult.Error) {
            val prev = usageAndSyncDao.getSyncSource(UMMAH_API_SOURCE_KEY)
            usageAndSyncDao.upsertSyncSource(
                DuaSyncSourceEntity(
                    url = UMMAH_API_SOURCE_KEY,
                    name = "UmmahAPI (ummahapi.com)",
                    lastSyncedAt = prev?.lastSyncedAt ?: 0L,
                    importedCount = prev?.importedCount ?: 0,
                    lastStatus = duasResult.message,
                    catalogChecksum = prev?.catalogChecksum.orEmpty(),
                    providerTotalCount = prev?.providerTotalCount ?: 0,
                ),
            )
            return@withContext UmmahSyncOutcome.Error(duasResult.message, duasResult.isRateLimited)
        }

        val remoteDuas = (duasResult as UmmahApiFetchResult.Success).value
        val checksum = computeCatalogChecksum(remoteDuas)
        val prev = usageAndSyncDao.getSyncSource(UMMAH_API_SOURCE_KEY)
        if (!force && prev != null && prev.catalogChecksum == checksum && duaDao.countAll() >= remoteDuas.size) {
            val updated = prev.copy(
                lastSyncedAt = System.currentTimeMillis(),
                lastStatus = "আপ-টু-ডেট (${remoteDuas.size}টি দোয়া)",
            )
            usageAndSyncDao.upsertSyncSource(updated)
            return@withContext UmmahSyncOutcome.SkippedFresh(updated.lastSyncedAt, remoteDuas.size)
        }

        val mergeStats = mergeRemoteDuasPreservingApprovedContent(remoteDuas)
        val now = System.currentTimeMillis()
        usageAndSyncDao.upsertSyncSource(
            DuaSyncSourceEntity(
                url = UMMAH_API_SOURCE_KEY,
                name = "UmmahAPI (ummahapi.com)",
                lastSyncedAt = now,
                importedCount = mergeStats.added + mergeStats.updated,
                lastStatus = "সিঙ্ক সফল: মোট ${remoteDuas.size} (${mergeStats.added} নতুন, ${mergeStats.updated} আপডেট)",
                catalogChecksum = checksum,
                providerTotalCount = remoteDuas.size,
            ),
        )

        UmmahSyncOutcome.Success(
            fetchedCount = remoteDuas.size,
            newlyAddedCount = mergeStats.added,
            updatedCount = mergeStats.updated,
            duplicateSkippedCount = mergeStats.duplicates,
            categoriesCount = syncedCats.size,
            catalogChecksum = checksum,
        )
    }

    suspend fun syncCategory(categorySlug: String): UmmahSyncOutcome = withContext(Dispatchers.IO) {
        when (val res = client.fetchByCategory(categorySlug)) {
            is UmmahApiFetchResult.Error -> UmmahSyncOutcome.Error(res.message, res.isRateLimited)
            is UmmahApiFetchResult.Success -> {
                val stats = mergeRemoteDuasPreservingApprovedContent(res.value)
                UmmahSyncOutcome.Success(
                    fetchedCount = res.value.size,
                    newlyAddedCount = stats.added,
                    updatedCount = stats.updated,
                    duplicateSkippedCount = stats.duplicates,
                    categoriesCount = 1,
                    catalogChecksum = computeCatalogChecksum(res.value),
                )
            }
        }
    }

    suspend fun searchRemoteAndCache(query: String): List<DuaEntity> = withContext(Dispatchers.IO) {
        when (val res = client.searchDuas(query)) {
            is UmmahApiFetchResult.Success -> {
                mergeRemoteDuasPreservingApprovedContent(res.value)
                res.value.map { UmmahApiParser.toDuaEntity(it) }
            }
            is UmmahApiFetchResult.Error -> emptyList()
        }
    }

    suspend fun fetchRandomAndCache(): DuaEntity? = withContext(Dispatchers.IO) {
        when (val res = client.fetchRandomDua()) {
            is UmmahApiFetchResult.Success -> {
                val dto = res.value ?: return@withContext null
                mergeRemoteDuasPreservingApprovedContent(listOf(dto))
                duaDao.getAnyDuaById("ummah_${dto.id}") ?: UmmahApiParser.toDuaEntity(dto)
            }
            is UmmahApiFetchResult.Error -> null
        }
    }

    suspend fun fetchByIdAndCache(remoteId: String): DuaEntity? = withContext(Dispatchers.IO) {
        when (val res = client.fetchDuaById(remoteId)) {
            is UmmahApiFetchResult.Success -> {
                val dto = res.value ?: return@withContext null
                mergeRemoteDuasPreservingApprovedContent(listOf(dto))
                duaDao.getAnyDuaById("ummah_${dto.id}") ?: UmmahApiParser.toDuaEntity(dto)
            }
            is UmmahApiFetchResult.Error -> null
        }
    }

    private data class MergeStats(val added: Int, val updated: Int, val duplicates: Int)

    private suspend fun mergeRemoteDuasPreservingApprovedContent(remoteList: List<UmmahDuaDto>): MergeStats {
        if (remoteList.isEmpty()) return MergeStats(0, 0, 0)
        val existingAll = duaDao.getAllCatalogDuas()
        val existingById = existingAll.associateBy { it.id }.toMutableMap()
        val existingByNormalizedArabic = existingAll
            .filter { it.arabicText.isNotBlank() }
            .associateBy { DuaEntity.normalizeArabicForDedup(it.arabicText) }
            .toMutableMap()

        val toUpsert = mutableListOf<DuaEntity>()
        var added = 0
        var updated = 0
        var duplicates = 0
        val now = System.currentTimeMillis()

        for (dto in remoteList) {
            val targetId = "ummah_${dto.id}"
            val normArabic = DuaEntity.normalizeArabicForDedup(dto.arabic)
            val existingSameId = existingById[targetId]
            val existingSameArabic = if (normArabic.length >= 8) existingByNormalizedArabic[normArabic] else null

            when {
                // Curated seed or approved Bengali entry already exists for this Arabic text: keep approved Bengali!
                existingSameArabic != null &&
                    existingSameArabic.sourceType != DuaSourceType.UMMAH_API &&
                    existingSameArabic.hasApprovedBengaliTranslation -> {
                    duplicates++
                }
                existingSameId != null -> {
                    val mapped = UmmahApiParser.toDuaEntity(
                        dto = dto,
                        preserveFavorite = existingSameId.isFavorite,
                        syncedAtMs = now,
                    ).copy(createdAt = existingSameId.createdAt)
                    if (mapped.contentHash != existingSameId.contentHash ||
                        mapped.englishTranslation != existingSameId.englishTranslation ||
                        mapped.transliteration != existingSameId.transliteration
                    ) {
                        toUpsert.add(mapped)
                        existingById[targetId] = mapped
                        updated++
                    } else {
                        duplicates++
                    }
                }
                existingSameArabic != null -> {
                    // Different remote ID or duplicate within feed with identical normalized Arabic
                    duplicates++
                }
                else -> {
                    val mapped = UmmahApiParser.toDuaEntity(
                        dto = dto,
                        preserveFavorite = false,
                        syncedAtMs = now,
                    ).copy(createdAt = now + added)
                    toUpsert.add(mapped)
                    existingById[mapped.id] = mapped
                    if (normArabic.length >= 8) existingByNormalizedArabic[normArabic] = mapped
                    added++
                }
            }
        }

        if (toUpsert.isNotEmpty()) {
            duaDao.insertAll(toUpsert)
        }
        return MergeStats(added = added, updated = updated, duplicates = duplicates)
    }

    private fun computeCatalogChecksum(items: List<UmmahDuaDto>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val canonical = items.sortedBy { it.id }
            .joinToString("\n") { "${it.id}|${it.arabic}|${it.translation}|${it.reference}" }
        val bytes = digest.digest(canonical.toByteArray(StandardCharsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val UMMAH_API_SOURCE_KEY = "https://ummahapi.com/api/duas"
        private val DEFAULT_STALE_INTERVAL_MS = TimeUnit.HOURS.toMillis(12)
    }
}
