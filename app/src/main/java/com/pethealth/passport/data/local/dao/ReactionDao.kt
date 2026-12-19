package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.pethealth.passport.data.local.entity.Reaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ReactionDao {
    @Query(
        "SELECT * FROM reactions WHERE targetType = :targetType AND targetId = :targetId " +
            "ORDER BY createdAt ASC"
    )
    fun observeReactions(targetType: String, targetId: Long): Flow<List<Reaction>>

    @Query(
        "SELECT COUNT(*) FROM reactions WHERE targetType = :targetType AND targetId = :targetId"
    )
    suspend fun countReactions(targetType: String, targetId: Long): Int

    @Query(
        "SELECT COUNT(*) FROM reactions WHERE targetType = :targetType AND targetId = :targetId"
    )
    fun observeReactionCount(targetType: String, targetId: Long): Flow<Int>

    @Query(
        "SELECT * FROM reactions WHERE targetType = :targetType ORDER BY createdAt ASC"
    )
    fun observeByTargetType(targetType: String): Flow<List<Reaction>>

    @Query("SELECT * FROM reactions ORDER BY id ASC")
    suspend fun getAllReactions(): List<Reaction>

    @Query("SELECT * FROM reactions WHERE targetType = :targetType AND targetId = :targetId " +
        "AND userId = :userId AND type = :type LIMIT 1")
    suspend fun getReaction(
        targetType: String,
        targetId: Long,
        userId: String,
        type: String = Reaction.TYPE_LIKE
    ): Reaction?

    @Insert
    suspend fun insertReaction(reaction: Reaction): Long

    @Delete
    suspend fun deleteReaction(reaction: Reaction)

    @Query("DELETE FROM reactions WHERE targetType = :targetType AND targetId = :targetId")
    suspend fun deleteForTarget(targetType: String, targetId: Long)

    @Query(
        "DELETE FROM reactions WHERE targetType = 'COMMENT' AND targetId IN " +
            "(SELECT id FROM comments WHERE postId = :postId)"
    )
    suspend fun deleteCommentReactionsForPost(postId: Long)

    @Query(
        "DELETE FROM reactions WHERE userId LIKE 'seed-%' " +
            "OR (targetType = 'POST' AND targetId NOT IN (SELECT id FROM posts)) " +
            "OR (targetType = 'COMMENT' AND targetId NOT IN (SELECT id FROM comments))"
    )
    suspend fun deleteDemoAndOrphanReactions()

    @Query("DELETE FROM reactions")
    suspend fun deleteAllReactions()
}
