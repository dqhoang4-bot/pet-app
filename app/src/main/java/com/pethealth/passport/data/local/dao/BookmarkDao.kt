package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.pethealth.passport.data.local.entity.Bookmark
import kotlinx.coroutines.flow.Flow

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeBookmarks(userId: String): Flow<List<Bookmark>>

    @Query("SELECT postId FROM bookmarks WHERE userId = :userId")
    fun observeBookmarkedPostIds(userId: String): Flow<List<Long>>

    @Query("SELECT * FROM bookmarks WHERE postId = :postId AND userId = :userId LIMIT 1")
    suspend fun getBookmark(postId: Long, userId: String): Bookmark?

    @Query("SELECT * FROM bookmarks ORDER BY id ASC")
    suspend fun getAllBookmarks(): List<Bookmark>

    @Insert
    suspend fun insertBookmark(bookmark: Bookmark): Long

    @Delete
    suspend fun deleteBookmark(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks WHERE postId = :postId")
    suspend fun deleteForPost(postId: Long)

    @Query("DELETE FROM bookmarks")
    suspend fun deleteAllBookmarks()
}
