package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.pethealth.passport.data.local.entity.FeedItem
import kotlinx.coroutines.flow.Flow

@Dao
interface FeedDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(item: FeedItem): Long

    @Query("DELETE FROM feed_items WHERE type = :type AND sourceId = :sourceId")
    suspend fun deleteBySource(type: String, sourceId: Long)

    @Query("SELECT * FROM feed_items ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<FeedItem>>

    @Query("SELECT * FROM feed_items ORDER BY createdAt DESC, id DESC")
    suspend fun getAll(): List<FeedItem>

    @Query("DELETE FROM feed_items")
    suspend fun deleteAll()

    @Query(
        "DELETE FROM feed_items WHERE " +
            "(type = 'POST' AND sourceId NOT IN (SELECT id FROM posts)) OR " +
            "(type = 'MEETUP' AND sourceId NOT IN (SELECT id FROM meetups)) OR " +
            "(type = 'ADOPTION' AND sourceId NOT IN (SELECT id FROM adoption_listings)) OR " +
            "(type IN ('LOST', 'FOUND') AND sourceId NOT IN (SELECT id FROM lost_found_reports))"
    )
    suspend fun cleanupOrphans()
}
