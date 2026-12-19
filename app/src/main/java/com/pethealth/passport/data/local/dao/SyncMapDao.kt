package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.pethealth.passport.data.local.entity.SyncEntity

@Dao
interface SyncMapDao {
    @Query("SELECT * FROM sync_entities WHERE entityType = :entityType AND localId = :localId")
    suspend fun get(entityType: String, localId: String): SyncEntity?

    @Query(
        "SELECT * FROM sync_entities WHERE entityType = :entityType " +
            "AND remoteId = :remoteId LIMIT 1"
    )
    suspend fun findByRemoteId(entityType: String, remoteId: String): SyncEntity?

    @Query(
        "SELECT * FROM sync_entities WHERE entityType = :entityType " +
            "AND parentRemoteId = :parentRemoteId AND remoteId = :remoteId LIMIT 1"
    )
    suspend fun findNested(
        entityType: String,
        parentRemoteId: String,
        remoteId: String
    ): SyncEntity?

    @Query("SELECT * FROM sync_entities WHERE entityType = :entityType")
    suspend fun getAll(entityType: String): List<SyncEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SyncEntity)

    @Query(
        "UPDATE sync_entities SET syncState = :state, lastError = :error, lastSyncedAt = :at " +
            "WHERE entityType = :entityType AND localId = :localId"
    )
    suspend fun setState(
        entityType: String,
        localId: String,
        state: String,
        error: String?,
        at: Long?
    )

    @Query("DELETE FROM sync_entities WHERE entityType = :entityType AND localId = :localId")
    suspend fun delete(entityType: String, localId: String)

    @Query("DELETE FROM sync_entities")
    suspend fun deleteAll()
}
