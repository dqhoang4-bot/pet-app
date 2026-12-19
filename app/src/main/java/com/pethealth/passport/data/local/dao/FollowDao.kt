package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.pethealth.passport.data.local.entity.Follow
import kotlinx.coroutines.flow.Flow

@Dao
interface FollowDao {
    @Query("SELECT * FROM follows WHERE followerUserId = :followerUserId ORDER BY createdAt DESC")
    fun observeFollowing(followerUserId: String): Flow<List<Follow>>

    @Query(
        "SELECT DISTINCT ownerUserId FROM follows WHERE followerUserId = :followerUserId"
    )
    fun observeFollowedOwnerIds(followerUserId: String): Flow<List<String>>

    @Query(
        "SELECT targetId FROM follows WHERE followerUserId = :followerUserId AND targetType = :targetType"
    )
    fun observeFollowedTargetIds(followerUserId: String, targetType: String): Flow<List<String>>

    @Query(
        "SELECT targetId FROM follows WHERE targetType = :targetType"
    )
    fun observeTargetIdsByType(targetType: String): Flow<List<String>>

    @Query(
        "SELECT COUNT(*) FROM follows WHERE followerUserId = :followerUserId"
    )
    fun observeFollowingCount(followerUserId: String): Flow<Int>

    @Query("SELECT * FROM follows ORDER BY id ASC")
    suspend fun getAllFollows(): List<Follow>

    @Query(
        "SELECT * FROM follows WHERE followerUserId = :followerUserId " +
            "AND targetType = :targetType AND targetId = :targetId LIMIT 1"
    )
    suspend fun get(
        followerUserId: String,
        targetType: String,
        targetId: String
    ): Follow?

    @Insert
    suspend fun insert(follow: Follow): Long

    @Delete
    suspend fun delete(follow: Follow)

    @Query(
        "SELECT COUNT(*) FROM follows WHERE targetType = :targetType AND targetId = :targetId"
    )
    fun observeFollowerCount(targetType: String, targetId: String): Flow<Int>

    @Query(
        "SELECT * FROM follows WHERE targetType = :targetType AND targetId = :targetId " +
            "ORDER BY createdAt DESC"
    )
    fun observeFollowers(targetType: String, targetId: String): Flow<List<Follow>>

    @Query("DELETE FROM follows WHERE ownerUserId LIKE 'seed-%'")
    suspend fun deleteDemoFollows()

    @Query("DELETE FROM follows")
    suspend fun deleteAll()
}
