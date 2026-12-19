package com.pethealth.passport.data.repository

import android.content.Context
import com.pethealth.passport.data.local.TransactionRunner
import com.pethealth.passport.data.local.dao.BookmarkDao
import com.pethealth.passport.data.local.dao.CommunityDao
import com.pethealth.passport.data.local.dao.NotificationDao
import com.pethealth.passport.data.local.dao.ReactionDao
import com.pethealth.passport.data.local.entity.Bookmark
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.Notification
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.PostImage
import com.pethealth.passport.data.local.entity.Reaction
import com.pethealth.passport.data.repository.FeedIndexWriter
import com.pethealth.passport.util.ImageStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class CommunityRepository(
    private val dao: CommunityDao,
    private val context: Context?,
    private val ownerNameProvider: () -> String,
    private val localUserIdProvider: () -> String,
    private val imageStorage: ImageStorage,
    private val imageReferences: ImageReferenceChecker,
    private val reactionDao: ReactionDao,
    private val bookmarkDao: BookmarkDao,
    private val notificationDao: NotificationDao,
    private val transactions: TransactionRunner,
    private val feedIndex: FeedIndexWriter,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val remoteSync: (suspend () -> Boolean)? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _cloudEnabled = MutableStateFlow(false)
    val cloudEnabled: StateFlow<Boolean> = _cloudEnabled

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing

    val posts: Flow<List<Post>> = dao.observePosts().map { items ->
        val userId = localUserIdProvider()
        items.filter { post ->
            post.visibility == Post.VISIBILITY_PUBLIC || post.authorUserId == userId
        }
    }

    val myPosts: Flow<List<Post>> = posts.map { items ->
        val userId = localUserIdProvider()
        val ownerName = ownerNameProvider()
        items.filter { post ->
            post.authorUserId?.let { it == userId } ?: (post.authorName == ownerName)
        }.sortedByDescending { it.createdAt }
    }

    val bookmarkedPostIds: Flow<Set<Long>> =
        bookmarkDao.observeBookmarkedPostIds(localUserIdProvider()).map { it.toSet() }

    val bookmarkedPosts: Flow<List<Post>> = combine(
        dao.observePosts(),
        bookmarkedPostIds
    ) { posts, ids ->
        posts.filter { it.id in ids }.sortedByDescending { it.createdAt }
    }

    val commentReactionSummary: Flow<com.pethealth.passport.data.local.model.ReactionSummary> =
        reactionDao.observeByTargetType(Reaction.TARGET_COMMENT).map { reactions ->
            val actorId = localUserIdProvider()
            com.pethealth.passport.data.local.model.ReactionSummary(
                counts = reactions.groupingBy { it.targetId }.eachCount(),
                reactedIds = reactions.filter { it.userId == actorId }
                    .map { it.targetId }
                    .toSet()
            )
        }

    suspend fun toggleCommentReaction(commentId: Long): Boolean =
        toggleReaction(Reaction.TARGET_COMMENT, commentId)

    fun post(id: Long): Flow<Post?> = dao.observePost(id).map { post ->
        val userId = localUserIdProvider()
        post?.takeIf {
            it.visibility == Post.VISIBILITY_PUBLIC ||
                it.authorUserId == userId ||
                (it.authorUserId == null && it.authorName == ownerNameProvider())
        }
    }

    fun comments(postId: Long): Flow<List<Comment>> = dao.observeComments(postId)

    fun postImages(postId: Long): Flow<List<PostImage>> = dao.observeImages(postId)

    val allPostImages: Flow<List<PostImage>> = dao.observeAllImages()

    suspend fun createPost(
        content: String,
        speciesTag: String,
        petName: String,
        imageUri: String?
    ): Long = createPost(
        content = content,
        speciesTag = speciesTag,
        petName = petName,
        imageUris = listOfNotNull(imageUri),
        petId = null,
        visibility = Post.VISIBILITY_PUBLIC
    )

    suspend fun createPost(
        content: String,
        speciesTag: String,
        petName: String,
        imageUris: List<String>,
        petId: Long? = null,
        visibility: String = Post.VISIBILITY_PUBLIC,
        contentType: String = Post.CONTENT_TYPE_POST,
        statusKey: String? = null
    ): Long {
        val cleanContent = content.trim()
        require(cleanContent.isNotEmpty()) { "Post content is required" }
        require(visibility in Post.VISIBILITIES) { "Unsupported post visibility $visibility" }
        require(contentType == Post.CONTENT_TYPE_POST || contentType == Post.CONTENT_TYPE_QUICK_STATUS) {
            "Unsupported post content type $contentType"
        }
        val cleanUris = imageUris.filter { it.isNotBlank() }
        require(cleanUris.size <= MAX_IMAGES) { "A post can have at most $MAX_IMAGES images" }
        val storedImages = copyImages(cleanUris)
        val now = clock()
        val actorId = requireLocalUserId()
        return try {
            transactions.runInTransaction {
                val postId = dao.insertPost(
                    Post(
                        authorName = ownerNameProvider(),
                        petName = petName.trim(),
                        speciesTag = speciesTag,
                        content = cleanContent,
                        imageUri = storedImages.firstOrNull(),
                        createdAt = now,
                        petId = petId,
                        visibility = visibility,
                        authorUserId = actorId,
                        contentType = contentType,
                        statusKey = statusKey
                    )
                )
                if (storedImages.isNotEmpty()) {
                    dao.insertImages(
                        storedImages.mapIndexed { index, uri ->
                            PostImage(postId = postId, imageUri = uri, position = index)
                        }
                    )
                }
                feedIndex.index(FeedItem.TYPE_POST, postId, now)
                postId
            }
        } catch (t: Throwable) {
            storedImages.forEach { cleanupImageIfUnused(imageStorage, imageReferences, it) }
            throw t
        }
    }

    suspend fun toggleLike(postId: Long) {
        toggleReaction(Reaction.TARGET_POST, postId)
    }

    suspend fun toggleReaction(
        targetType: String,
        targetId: Long,
        type: String = Reaction.TYPE_LIKE
    ): Boolean = transactions.runInTransaction {
        val actorId = requireLocalUserId()
        val now = clock()
        val existing = reactionDao.getReaction(targetType, targetId, actorId, type)
        if (existing != null) {
            reactionDao.deleteReaction(existing)
            updateLegacyCounter(targetType, targetId, actorId, added = false)
            false
        } else {
            reactionDao.insertReaction(
                Reaction(
                    targetType = targetType,
                    targetId = targetId,
                    userId = actorId,
                    type = type,
                    createdAt = now
                )
            )
            updateLegacyCounter(targetType, targetId, actorId, added = true)
            notifyReaction(targetType, targetId, actorId, now)
            true
        }
    }

    suspend fun toggleBookmark(postId: Long): Boolean = transactions.runInTransaction {
        val actorId = requireLocalUserId()
        val post = dao.getPost(postId) ?: throw NoSuchElementException("Post $postId was not found")
        val existing = bookmarkDao.getBookmark(postId, actorId)
        if (existing != null) {
            bookmarkDao.deleteBookmark(existing)
            false
        } else {
            bookmarkDao.insertBookmark(Bookmark(postId = postId, userId = actorId, createdAt = clock()))
            post
            true
        }
    }

    suspend fun addComment(postId: Long, content: String, parentId: Long? = null): Long {
        val clean = content.trim()
        require(clean.isNotEmpty()) { "Comment content is required" }
        return transactions.runInTransaction {
            val post = dao.getPost(postId) ?: throw NoSuchElementException("Post $postId was not found")
            val parent = if (parentId != null) {
                val value = dao.getComment(parentId)
                    ?: throw NoSuchElementException("Comment $parentId was not found")
                require(value.postId == postId) { "Reply parent belongs to another post" }
                require(value.parentId == null) { "Only one level of replies is supported" }
                value
            } else {
                null
            }
            val actorId = requireLocalUserId()
            val now = clock()
            val id = dao.insertComment(
                Comment(
                    postId = postId,
                    parentId = parentId,
                    authorName = ownerNameProvider(),
                    content = clean,
                    createdAt = now,
                    authorUserId = actorId
                )
            )
            dao.bumpCommentCount(postId, 1)
            val recipient = parent?.authorUserId ?: post.authorUserId
            if (recipient != null && recipient != actorId) {
                notificationDao.insert(
                    Notification(
                        recipientUserId = recipient,
                        actorUserId = actorId,
                        actorName = ownerNameProvider(),
                        type = if (parent != null) {
                            Notification.TYPE_REPLY
                        } else {
                            Notification.TYPE_COMMENT
                        },
                        targetType = Notification.TARGET_POST,
                        targetId = postId,
                        message = "${ownerNameProvider()} đã bình luận về bài viết của bạn",
                        createdAt = now
                    )
                )
            }
            id
        }
    }

    suspend fun deleteComment(commentId: Long) {
        val comment = dao.getComment(commentId)
            ?: throw NoSuchElementException("Comment $commentId was not found")
        require(comment.authorUserId == requireLocalUserId() || (comment.authorUserId == null && comment.authorName == ownerNameProvider())) {
            "Only the author can delete this comment"
        }
        val replies = dao.getReplies(commentId)
        transactions.runInTransaction {
            replies.forEach { reply ->
                reactionDao.deleteForTarget(Reaction.TARGET_COMMENT, reply.id)
                dao.deleteComment(reply)
            }
            reactionDao.deleteForTarget(Reaction.TARGET_COMMENT, commentId)
            dao.deleteComment(comment)
            dao.bumpCommentCount(comment.postId, -(replies.size + 1))
        }
    }

    suspend fun deletePost(post: Post) {
        require(isPostOwner(post)) { "Only the author can delete this post" }
        val imageUris = (listOfNotNull(post.imageUri) + dao.getImages(post.id).map { it.imageUri })
            .filter { it.isNotBlank() }
            .distinctBy { it.removePrefix("file://") }
        transactions.runInTransaction {
            reactionDao.deleteCommentReactionsForPost(post.id)
            reactionDao.deleteForTarget(Reaction.TARGET_POST, post.id)
            bookmarkDao.deleteForPost(post.id)
            dao.deletePost(post)
            feedIndex.remove(FeedItem.TYPE_POST, post.id)
        }
        imageUris.forEach { cleanupImageIfUnused(imageStorage, imageReferences, it) }
    }

    fun refresh() {
        scope.launch {
            _refreshing.value = true
            try {
                refreshRemote()
            } finally {
                _refreshing.value = false
            }
        }
    }

    suspend fun refreshRemote() {
        val sync = remoteSync
        if (sync != null) {
            if (!firebaseReady()) {
                _cloudEnabled.value = false
                return
            }
            _cloudEnabled.value = true
            _refreshing.value = true
            try {
                runCatching { sync() }.onSuccess {
                    _cloudEnabled.value = it
                }.onFailure {
                    _cloudEnabled.value = false
                }
            } finally {
                _refreshing.value = false
            }
            return
        }
        if (!firebaseReady()) {
            _cloudEnabled.value = false
            return
        }
        _cloudEnabled.value = true
        _refreshing.value = true
        runCatching {
            val snapshot = FirebaseBridge.firestore(context!!)
                .collection("posts")
                .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(50)
                .get()
                .await()

            snapshot.documents.forEach { doc ->
                val remoteId = doc.id
                val author = doc.getString("authorName") ?: "Pet lover"
                val petName = doc.getString("petName") ?: ""
                val tag = doc.getString("speciesTag") ?: "other"
                val body = doc.getString("content") ?: return@forEach
                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                val likes = doc.getLong("likeCount")?.toInt() ?: 0
                val comments = doc.getLong("commentCount")?.toInt() ?: 0
                val existing = dao.getPostByRemoteId(remoteId)
                if (existing == null) {
                    val newId = dao.insertPost(
                        Post(
                            remoteId = remoteId,
                            authorName = author,
                            petName = petName,
                            speciesTag = tag,
                            content = body,
                            createdAt = createdAt,
                            likeCount = likes,
                            commentCount = comments,
                            pendingSync = false
                        )
                    )
                    feedIndex.index(FeedItem.TYPE_POST, newId, createdAt)
                } else {
                    dao.updatePost(
                        existing.copy(
                            authorName = author,
                            petName = petName,
                            speciesTag = tag,
                            content = body,
                            likeCount = likes,
                            commentCount = comments,
                            pendingSync = false
                        )
                    )
                }
            }
        }.onFailure {
            _cloudEnabled.value = false
        }
        _refreshing.value = false
    }

    private suspend fun updateLegacyCounter(
        targetType: String,
        targetId: Long,
        actorId: String,
        added: Boolean
    ) {
        when (targetType) {
            Reaction.TARGET_POST -> {
                val post = dao.getPost(targetId) ?: return
                val delta = if (added) 1 else -1
                dao.setLike(targetId, added, (post.likeCount + delta).coerceAtLeast(0))
            }
            Reaction.TARGET_COMMENT -> {
                dao.getComment(targetId)
                    ?: throw NoSuchElementException("Comment $targetId was not found")
            }
            else -> Unit
        }
    }

    private suspend fun notifyReaction(
        targetType: String,
        targetId: Long,
        actorId: String,
        now: Long
    ) {
        val recipient: String?
        val notifyTargetId: Long
        if (targetType == Reaction.TARGET_POST) {
            val post = dao.getPost(targetId)
            recipient = post?.authorUserId
            notifyTargetId = targetId
        } else if (targetType == Reaction.TARGET_COMMENT) {
            val comment = dao.getComment(targetId)
            recipient = comment?.authorUserId
            notifyTargetId = comment?.postId ?: targetId
        } else {
            recipient = null
            notifyTargetId = targetId
        }
        if (recipient != null && recipient != actorId) {
            notificationDao.insert(
                Notification(
                    recipientUserId = recipient,
                    actorUserId = actorId,
                    actorName = ownerNameProvider(),
                    type = Notification.TYPE_REACTION,
                    targetType = Notification.TARGET_POST,
                    targetId = notifyTargetId,
                    message = "${ownerNameProvider()} đã thả cảm xúc về nội dung của bạn",
                    createdAt = now
                )
            )
        }
    }

    private suspend fun copyImages(uris: List<String>): List<String> {
        val stored = mutableListOf<String>()
        try {
            uris.forEach { uri ->
                val copied = imageStorage.copyToInternal(uri)
                    ?: throw IllegalStateException("Could not copy post image to internal storage")
                stored.add(copied)
            }
        } catch (t: Throwable) {
            stored.forEach { cleanupImageIfUnused(imageStorage, imageReferences, it) }
            throw t
        }
        return stored
    }

    private fun isPostOwner(post: Post): Boolean {
        val actorId = localUserIdProvider()
        return post.authorUserId?.let { it == actorId }
            ?: (post.authorName == ownerNameProvider())
    }

    private fun requireLocalUserId(): String =
        localUserIdProvider().takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Local user ID is not available")

    private fun firebaseReady(): Boolean = context != null && FirebaseBridge.isAvailable(context)

    companion object {
        const val MAX_IMAGES = 10
    }
}

/**
 * Isolates the optional Firebase dependency so the rest of the app stays
 * fully functional in offline mode.
 */
private object FirebaseBridge {
    fun isAvailable(context: Context): Boolean = runCatching {
        com.google.firebase.FirebaseApp.getApps(context).isNotEmpty()
    }.getOrDefault(false)

    fun firestore(context: Context): com.google.firebase.firestore.FirebaseFirestore =
        com.google.firebase.firestore.FirebaseFirestore.getInstance()
}
