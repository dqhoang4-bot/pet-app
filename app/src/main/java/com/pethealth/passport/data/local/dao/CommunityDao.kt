package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.PostImage
import kotlinx.coroutines.flow.Flow

@Dao
interface CommunityDao {
    @Query("SELECT * FROM posts ORDER BY createdAt DESC")
    fun observePosts(): Flow<List<Post>>

    @Query("SELECT * FROM posts WHERE id = :id")
    fun observePost(id: Long): Flow<Post?>

    @Query("SELECT * FROM posts WHERE id = :id")
    suspend fun getPost(id: Long): Post?

    @Query("SELECT * FROM posts WHERE remoteId = :remoteId LIMIT 1")
    suspend fun getPostByRemoteId(remoteId: String): Post?

    @Query("SELECT * FROM posts ORDER BY id ASC")
    suspend fun getAllPosts(): List<Post>

    @Insert
    suspend fun insertPost(post: Post): Long

    @Update
    suspend fun updatePost(post: Post)

    @Delete
    suspend fun deletePost(post: Post)

    @Query("UPDATE posts SET likedByMe = :liked, likeCount = :count WHERE id = :id")
    suspend fun setLike(id: Long, liked: Boolean, count: Int)

    @Query("UPDATE posts SET commentCount = commentCount + :delta WHERE id = :id")
    suspend fun bumpCommentCount(id: Long, delta: Int)

    @Query("UPDATE posts SET remoteId = :remoteId, pendingSync = 0 WHERE id = :id")
    suspend fun setRemoteId(id: Long, remoteId: String)

    @Query("UPDATE posts SET pendingSync = 1 WHERE id = :id")
    suspend fun markPending(id: Long)

    @Query("SELECT * FROM comments WHERE postId = :postId ORDER BY createdAt ASC")
    fun observeComments(postId: Long): Flow<List<Comment>>

    @Query("SELECT * FROM comments WHERE postId = :postId ORDER BY createdAt ASC")
    suspend fun getComments(postId: Long): List<Comment>

    @Query("SELECT * FROM comments ORDER BY id ASC")
    suspend fun getAllComments(): List<Comment>

    @Query("SELECT * FROM comments WHERE id = :id")
    suspend fun getComment(id: Long): Comment?

    @Query("SELECT * FROM comments WHERE parentId = :parentId ORDER BY createdAt ASC")
    suspend fun getReplies(parentId: Long): List<Comment>

    @Insert
    suspend fun insertComment(comment: Comment): Long

    @Update
    suspend fun updateComment(comment: Comment)

    @Delete
    suspend fun deleteComment(comment: Comment)

    @Query("SELECT * FROM post_images ORDER BY postId ASC, position ASC")
    fun observeAllImages(): Flow<List<PostImage>>

    @Query("SELECT * FROM post_images WHERE postId = :postId ORDER BY position ASC, id ASC")
    fun observeImages(postId: Long): Flow<List<PostImage>>

    @Query("SELECT * FROM post_images WHERE postId = :postId ORDER BY position ASC, id ASC")
    suspend fun getImages(postId: Long): List<PostImage>

    @Insert
    suspend fun insertImages(images: List<PostImage>)

    @Query("DELETE FROM post_images WHERE postId = :postId")
    suspend fun deleteImages(postId: Long)

    @Query("DELETE FROM posts WHERE authorUserId LIKE 'seed-%'")
    suspend fun deleteDemoPosts()

    @Query("DELETE FROM posts")
    suspend fun deleteAllPosts()

    @Query("DELETE FROM comments")
    suspend fun deleteAllComments()

    @Query("DELETE FROM post_images")
    suspend fun deleteAllPostImages()
}
