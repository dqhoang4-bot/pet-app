package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.pethealth.passport.data.local.entity.QuickStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface QuickStatusDao {
    @Query("SELECT * FROM quick_statuses ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<QuickStatus>>

    @Query("SELECT * FROM quick_statuses WHERE id = :id")
    suspend fun get(id: Long): QuickStatus?

    @Insert
    suspend fun insert(status: QuickStatus): Long

    @Delete
    suspend fun delete(status: QuickStatus)

    @Query("DELETE FROM quick_statuses WHERE authorUserId LIKE 'seed-%'")
    suspend fun deleteDemoStatuses()

    @Query("DELETE FROM quick_statuses")
    suspend fun deleteAll()
}
