package com.example.data.local.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "dua_collections")
data class DuaCollectionEntity(
    @androidx.room.PrimaryKey val id: String,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "dua_collection_items",
    primaryKeys = ["collectionId", "duaId"],
    foreignKeys = [
        ForeignKey(
            entity = DuaCollectionEntity::class,
            parentColumns = ["id"],
            childColumns = ["collectionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["collectionId"]),
        Index(value = ["duaId"]),
    ],
)
data class DuaCollectionCrossRef(
    val collectionId: String,
    val duaId: String,
    val addedAt: Long = System.currentTimeMillis(),
)

@Dao
interface CollectionDao {
    @Query("SELECT * FROM dua_collections ORDER BY updatedAt DESC, createdAt DESC")
    fun observeCollections(): Flow<List<DuaCollectionEntity>>

    @Query("SELECT * FROM dua_collection_items ORDER BY addedAt DESC")
    fun observeAllCrossRefs(): Flow<List<DuaCollectionCrossRef>>

    @Query(
        """
        SELECT d.* FROM duas d
        INNER JOIN dua_collection_items ci ON d.id = ci.duaId
        WHERE ci.collectionId = :collectionId
        ORDER BY ci.addedAt DESC
        """,
    )
    fun observeDuasInCollection(collectionId: String): Flow<List<DuaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: DuaCollectionEntity)

    @Query("UPDATE dua_collections SET name = :newName, updatedAt = :updatedAt WHERE id = :id")
    suspend fun renameCollection(id: String, newName: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM dua_collections WHERE id = :id")
    suspend fun deleteCollection(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addDuaToCollection(ref: DuaCollectionCrossRef)

    @Query("DELETE FROM dua_collection_items WHERE collectionId = :collectionId AND duaId = :duaId")
    suspend fun removeDuaFromCollection(collectionId: String, duaId: String)

    @Query("UPDATE dua_collections SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchCollection(id: String, updatedAt: Long = System.currentTimeMillis())

    @Transaction
    suspend fun moveDuaToCollection(duaId: String, fromCollectionId: String?, toCollectionId: String) {
        if (!fromCollectionId.isNullOrBlank() && fromCollectionId != toCollectionId) {
            removeDuaFromCollection(fromCollectionId, duaId)
        }
        addDuaToCollection(DuaCollectionCrossRef(collectionId = toCollectionId, duaId = duaId))
        touchCollection(toCollectionId)
    }

    @Query("SELECT COUNT(*) FROM dua_collections")
    suspend fun countCollections(): Int

    @Query("SELECT * FROM dua_collections WHERE id = :id LIMIT 1")
    suspend fun getCollectionById(id: String): DuaCollectionEntity?
}
