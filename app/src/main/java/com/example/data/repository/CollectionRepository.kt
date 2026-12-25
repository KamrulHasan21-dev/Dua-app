package com.example.data.repository

import com.example.data.local.db.CollectionDao
import com.example.data.local.db.DuaCollectionCrossRef
import com.example.data.local.db.DuaCollectionEntity
import com.example.data.local.db.DuaEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.UUID

data class CollectionWithCount(
    val collection: DuaCollectionEntity,
    val duaIds: List<String>,
) {
    val count: Int get() = duaIds.size
}

class CollectionRepository(
    private val collectionDao: CollectionDao,
) {
    val collectionsWithCounts: Flow<List<CollectionWithCount>> = combine(
        collectionDao.observeCollections(),
        collectionDao.observeAllCrossRefs(),
    ) { collections, refs ->
        val byCollection = refs.groupBy { it.collectionId }
        collections.map { col ->
            CollectionWithCount(
                collection = col,
                duaIds = byCollection[col.id].orEmpty().map { it.duaId },
            )
        }
    }

    fun observeDuasInCollection(collectionId: String): Flow<List<DuaEntity>> =
        collectionDao.observeDuasInCollection(collectionId)

    suspend fun createCollection(name: String): DuaCollectionEntity? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val entity = DuaCollectionEntity(
            id = "col_${UUID.randomUUID()}",
            name = trimmed,
        )
        collectionDao.insertCollection(entity)
        return entity
    }

    suspend fun renameCollection(id: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        collectionDao.renameCollection(id = id, newName = trimmed)
        return true
    }

    suspend fun deleteCollection(id: String) {
        collectionDao.deleteCollection(id)
    }

    suspend fun addDuaToCollection(collectionId: String, duaId: String) {
        collectionDao.addDuaToCollection(DuaCollectionCrossRef(collectionId = collectionId, duaId = duaId))
        collectionDao.touchCollection(collectionId)
    }

    suspend fun removeDuaFromCollection(collectionId: String, duaId: String) {
        collectionDao.removeDuaFromCollection(collectionId = collectionId, duaId = duaId)
        collectionDao.touchCollection(collectionId)
    }

    suspend fun moveDuaToCollection(duaId: String, fromCollectionId: String?, toCollectionId: String) {
        collectionDao.moveDuaToCollection(duaId, fromCollectionId, toCollectionId)
    }
}
