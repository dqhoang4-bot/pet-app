package com.pethealth.passport.data.repository

import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.pethealth.passport.data.local.dao.BookmarkDao
import com.pethealth.passport.data.local.dao.CommunityDao
import com.pethealth.passport.data.local.dao.FeedDao
import com.pethealth.passport.data.local.dao.NotificationDao
import com.pethealth.passport.data.local.dao.ReactionDao
import com.pethealth.passport.data.local.entity.Bookmark
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.Notification
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.PostImage
import com.pethealth.passport.data.local.entity.Reaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeFeedDao : FeedDao {
    private val items = MutableStateFlow<List<FeedItem>>(emptyList())
    private var nextId = 1L

    override suspend fun insertIgnore(item: FeedItem): Long {
        val duplicate = items.value.any { it.type == item.type && it.sourceId == item.sourceId }
        if (duplicate) return -1L
        val id = nextId++
        items.value = items.value + item.copy(id = id)
        return id
    }

    override suspend fun deleteBySource(type: String, sourceId: Long) {
        items.value = items.value.filterNot { it.type == type && it.sourceId == sourceId }
    }

    override fun observeAll(): Flow<List<FeedItem>> =
        items.map { list ->
            list.sortedWith(
                compareByDescending<FeedItem> { it.createdAt }.thenByDescending { it.id }
            )
        }

    override suspend fun getAll(): List<FeedItem> = items.value

    override suspend fun deleteAll() {
        items.value = emptyList()
    }

    override suspend fun cleanupOrphans() {
        // Domain tables are managed by fakes in separate repositories; nothing to prune here.
    }

    fun snapshot(): List<FeedItem> = items.value
}

class FakeCommunityDao : CommunityDao {
    private val posts = MutableStateFlow<List<Post>>(emptyList())
    private val comments = MutableStateFlow<List<Comment>>(emptyList())
    private val images = MutableStateFlow<List<PostImage>>(emptyList())
    private var nextPostId = 1L
    private var nextCommentId = 1L
    private var nextImageId = 1L

    override fun observePosts(): Flow<List<Post>> =
        posts.map { list -> list.sortedByDescending { it.createdAt } }

    override fun observePost(id: Long): Flow<Post?> =
        posts.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun getPost(id: Long): Post? = posts.value.firstOrNull { it.id == id }

    override suspend fun getPostByRemoteId(remoteId: String): Post? =
        posts.value.firstOrNull { it.remoteId == remoteId }

    override suspend fun getAllPosts(): List<Post> = posts.value

    override suspend fun insertPost(post: Post): Long {
        val id = if (post.id != 0L) post.id else nextPostId++
        posts.value = posts.value + post.copy(id = id)
        return id
    }

    override suspend fun updatePost(post: Post) {
        posts.value = posts.value.map { if (it.id == post.id) post else it }
    }

    override suspend fun deletePost(post: Post) {
        posts.value = posts.value.filterNot { it.id == post.id }
        comments.value = comments.value.filterNot { it.postId == post.id }
        images.value = images.value.filterNot { it.postId == post.id }
    }

    override suspend fun setLike(id: Long, liked: Boolean, count: Int) {
        posts.value = posts.value.map {
            if (it.id == id) it.copy(likedByMe = liked, likeCount = count) else it
        }
    }

    override suspend fun bumpCommentCount(id: Long, delta: Int) {
        posts.value = posts.value.map {
            if (it.id == id) it.copy(commentCount = (it.commentCount + delta).coerceAtLeast(0)) else it
        }
    }

    override suspend fun setRemoteId(id: Long, remoteId: String) {
        posts.value = posts.value.map {
            if (it.id == id) it.copy(remoteId = remoteId, pendingSync = false) else it
        }
    }

    override suspend fun markPending(id: Long) {
        posts.value = posts.value.map { if (it.id == id) it.copy(pendingSync = true) else it }
    }

    override fun observeComments(postId: Long): Flow<List<Comment>> =
        comments.map { list -> list.filter { it.postId == postId }.sortedBy { it.createdAt } }

    override suspend fun getComments(postId: Long): List<Comment> =
        comments.value.filter { it.postId == postId }.sortedBy { it.createdAt }

    override suspend fun getAllComments(): List<Comment> = comments.value

    override suspend fun getComment(id: Long): Comment? = comments.value.firstOrNull { it.id == id }

    override suspend fun getReplies(parentId: Long): List<Comment> =
        comments.value.filter { it.parentId == parentId }.sortedBy { it.createdAt }

    override suspend fun insertComment(comment: Comment): Long {
        val id = if (comment.id != 0L) comment.id else nextCommentId++
        comments.value = comments.value + comment.copy(id = id)
        return id
    }

    override suspend fun updateComment(comment: Comment) {
        comments.value = comments.value.map { if (it.id == comment.id) comment else it }
    }

    override suspend fun deleteComment(comment: Comment) {
        comments.value = comments.value.filterNot { it.id == comment.id }
    }

    override fun observeAllImages(): Flow<List<PostImage>> = images

    override fun observeImages(postId: Long): Flow<List<PostImage>> =
        images.map { list -> list.filter { it.postId == postId }.sortedBy { it.position } }

    override suspend fun getImages(postId: Long): List<PostImage> =
        images.value.filter { it.postId == postId }.sortedBy { it.position }

    override suspend fun insertImages(images: List<PostImage>) {
        images.forEach { image ->
            val id = if (image.id != 0L) image.id else nextImageId++
            this.images.value = this.images.value + image.copy(id = id)
        }
    }

    override suspend fun deleteImages(postId: Long) {
        images.value = images.value.filterNot { it.postId == postId }
    }

    override suspend fun deleteDemoPosts() {
        val demoIds = posts.value.filter { it.authorUserId?.startsWith("seed-") == true }.map { it.id }.toSet()
        posts.value = posts.value.filterNot { it.id in demoIds }
        comments.value = comments.value.filterNot { it.postId in demoIds }
        images.value = images.value.filterNot { it.postId in demoIds }
    }

    override suspend fun deleteAllPosts() {
        posts.value = emptyList()
    }

    override suspend fun deleteAllComments() {
        comments.value = emptyList()
    }

    override suspend fun deleteAllPostImages() {
        images.value = emptyList()
    }
}

class FakeReactionDao : ReactionDao {
    private val reactions = MutableStateFlow<List<Reaction>>(emptyList())
    private var nextId = 1L

    override fun observeReactions(targetType: String, targetId: Long): Flow<List<Reaction>> =
        reactions.map { list ->
            list.filter { it.targetType == targetType && it.targetId == targetId }
                .sortedBy { it.createdAt }
        }

    override suspend fun countReactions(targetType: String, targetId: Long): Int =
        reactions.value.count { it.targetType == targetType && it.targetId == targetId }

    override fun observeReactionCount(targetType: String, targetId: Long): Flow<Int> =
        reactions.map { list -> list.count { it.targetType == targetType && it.targetId == targetId } }

    override fun observeByTargetType(targetType: String): Flow<List<Reaction>> =
        reactions.map { list ->
            list.filter { it.targetType == targetType }.sortedBy { it.createdAt }
        }

    override suspend fun getAllReactions(): List<Reaction> = reactions.value

    override suspend fun getReaction(
        targetType: String,
        targetId: Long,
        userId: String,
        type: String
    ): Reaction? = reactions.value.firstOrNull {
        it.targetType == targetType && it.targetId == targetId && it.userId == userId && it.type == type
    }

    override suspend fun insertReaction(reaction: Reaction): Long {
        if (getReaction(reaction.targetType, reaction.targetId, reaction.userId, reaction.type) != null) {
            throw IllegalStateException("duplicate reaction")
        }
        val id = nextId++
        reactions.value = reactions.value + reaction.copy(id = id)
        return id
    }

    override suspend fun deleteReaction(reaction: Reaction) {
        reactions.value = reactions.value.filterNot { it.id == reaction.id }
    }

    override suspend fun deleteForTarget(targetType: String, targetId: Long) {
        reactions.value = reactions.value.filterNot {
            it.targetType == targetType && it.targetId == targetId
        }
    }

    override suspend fun deleteCommentReactionsForPost(postId: Long) {
        reactions.value = reactions.value.filterNot { it.targetType == Reaction.TARGET_COMMENT }
    }

    override suspend fun deleteDemoAndOrphanReactions() {
        reactions.value = reactions.value.filterNot { it.userId.startsWith("seed-") }
    }

    override suspend fun deleteAllReactions() {
        reactions.value = emptyList()
    }
}

class FakeBookmarkDao : BookmarkDao {
    private val bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
    private var nextId = 1L

    override fun observeBookmarks(userId: String): Flow<List<Bookmark>> =
        bookmarks.map { list -> list.filter { it.userId == userId }.sortedByDescending { it.createdAt } }

    override fun observeBookmarkedPostIds(userId: String): Flow<List<Long>> =
        bookmarks.map { list -> list.filter { it.userId == userId }.map { it.postId } }

    override suspend fun getBookmark(postId: Long, userId: String): Bookmark? =
        bookmarks.value.firstOrNull { it.postId == postId && it.userId == userId }

    override suspend fun getAllBookmarks(): List<Bookmark> = bookmarks.value

    override suspend fun insertBookmark(bookmark: Bookmark): Long {
        if (getBookmark(bookmark.postId, bookmark.userId) != null) {
            throw IllegalStateException("duplicate bookmark")
        }
        val id = nextId++
        bookmarks.value = bookmarks.value + bookmark.copy(id = id)
        return id
    }

    override suspend fun deleteBookmark(bookmark: Bookmark) {
        bookmarks.value = bookmarks.value.filterNot { it.id == bookmark.id }
    }

    override suspend fun deleteForPost(postId: Long) {
        bookmarks.value = bookmarks.value.filterNot { it.postId == postId }
    }

    override suspend fun deleteAllBookmarks() {
        bookmarks.value = emptyList()
    }
}

class FakeNotificationDao : NotificationDao {
    private val notifications = MutableStateFlow<List<Notification>>(emptyList())
    private var nextId = 1L

    override fun observeForUser(userId: String): Flow<List<Notification>> =
        notifications.map { list ->
            list.filter { it.recipientUserId == userId }
                .sortedWith(compareByDescending<Notification> { it.createdAt }.thenByDescending { it.id })
        }

    override fun observeUnreadCount(userId: String): Flow<Int> =
        notifications.map { list -> list.count { it.recipientUserId == userId && !it.read } }

    override suspend fun get(id: Long): Notification? = notifications.value.firstOrNull { it.id == id }

    override suspend fun getAllNotifications(): List<Notification> = notifications.value

    override suspend fun insert(notification: Notification): Long {
        val id = nextId++
        notifications.value = notifications.value + notification.copy(id = id)
        return id
    }

    override suspend fun markRead(id: Long) {
        notifications.value = notifications.value.map {
            if (it.id == id) it.copy(read = true) else it
        }
    }

    override suspend fun markAllRead(userId: String) {
        notifications.value = notifications.value.map {
            if (it.recipientUserId == userId) it.copy(read = true) else it
        }
    }

    override suspend fun deleteAll() {
        notifications.value = emptyList()
    }

    fun snapshot(): List<Notification> = notifications.value
}
