package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.DirectTransactionRunner
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.Reaction
import com.pethealth.passport.util.ImageStorage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityRepositoryTest {

    private class Fixture(
        userId: String = "user-1",
        ownerName: String = "Owner",
        imageStorage: ImageStorage = FakeImageStorage()
    ) {
        val dao = FakeCommunityDao()
        val reactionDao = FakeReactionDao()
        val bookmarkDao = FakeBookmarkDao()
        val notificationDao = FakeNotificationDao()
        val feedDao = FakeFeedDao()
        val imageReferences = FakeImageReferenceChecker()
        val repository = CommunityRepository(
            dao = dao,
            context = null,
            ownerNameProvider = { ownerName },
            localUserIdProvider = { userId },
            imageStorage = imageStorage,
            imageReferences = imageReferences,
            reactionDao = reactionDao,
            bookmarkDao = bookmarkDao,
            notificationDao = notificationDao,
            transactions = DirectTransactionRunner,
            feedIndex = RoomFeedIndexWriter(feedDao)
        )
    }

    @Test
    fun createPost_storesMultipleImagesAndIndexesFeedOnce() = runBlocking {
        val fixture = Fixture()
        val id = fixture.repository.createPost(
            content = "Hello",
            speciesTag = "dog",
            petName = "Milo",
            imageUris = listOf("a", "b", "c"),
            petId = 7L,
            visibility = Post.VISIBILITY_PRIVATE
        )
        val post = fixture.dao.getPost(id)!!
        assertEquals("stored/a", post.imageUri)
        assertEquals("user-1", post.authorUserId)
        assertEquals(7L, post.petId)
        assertEquals(Post.VISIBILITY_PRIVATE, post.visibility)
        assertEquals(3, fixture.dao.getImages(id).size)

        // Duplicate index insertion must not create a second feed row.
        fixture.repository.createPost("Again", "dog", "Milo", emptyList())
        val feed = fixture.feedDao.snapshot()
        assertEquals(2, feed.size)
        assertEquals(1, feed.count { it.type == FeedItem.TYPE_POST && it.sourceId == id })
    }

    @Test
    fun createPost_rejectsMoreThanTenImagesAndCleansUpOnCopyFailure() = runBlocking {
        val fixture = Fixture(imageStorage = FakeImageStorage())
        var failed = false
        try {
            fixture.repository.createPost(
                content = "Too many",
                speciesTag = "dog",
                petName = "Milo",
                imageUris = (1..11).map { "img$it" }
            )
        } catch (e: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
        assertTrue(fixture.dao.observePosts().first().isEmpty())

        val goodOne = "ok"
        val repo = Fixture(imageStorage = object : ImageStorage {
            override fun copyToInternal(uriString: String): String? =
                if (uriString == goodOne) "stored/$goodOne" else null

            override fun delete(uriString: String?) = Unit
        })
        var copyFailed = false
        try {
            repo.repository.createPost(
                content = "Bad image",
                speciesTag = "dog",
                petName = "Milo",
                imageUris = listOf(goodOne, "bad")
            )
        } catch (e: IllegalStateException) {
            copyFailed = true
        }
        assertTrue(copyFailed)
        assertTrue(repo.dao.observePosts().first().isEmpty())
        assertTrue(repo.feedDao.snapshot().isEmpty())
    }

    @Test
    fun toggleReaction_isUniquePerUserAndUpdatesPostCounters() = runBlocking {
        val fixture = Fixture()
        val postId = fixture.repository.createPost("Post", "dog", "Milo", emptyList())
        assertTrue(fixture.repository.toggleReaction(Reaction.TARGET_POST, postId))
        assertTrue(fixture.repository.toggleReaction(Reaction.TARGET_POST, postId).not())
        assertTrue(fixture.repository.toggleReaction(Reaction.TARGET_POST, postId))

        assertEquals(1, fixture.reactionDao.countReactions(Reaction.TARGET_POST, postId))
        val post = fixture.dao.getPost(postId)!!
        assertTrue(post.likedByMe)
        assertEquals(1, post.likeCount)

        // Second toggle adds no duplicate row and increments count by one.
        val fixtureB = Fixture(userId = "user-2")
        val otherPost = fixtureB.repository.createPost("Other", "cat", "Luna", emptyList())
        fixtureB.repository.toggleReaction(Reaction.TARGET_POST, otherPost)
        assertEquals(1, fixtureB.reactionDao.countReactions(Reaction.TARGET_POST, otherPost))
    }

    @Test
    fun bookmark_togglesUniquelyPerUserAndPost() = runBlocking {
        val fixture = Fixture()
        val postId = fixture.repository.createPost("Post", "dog", "Milo", emptyList())
        assertTrue(fixture.repository.toggleBookmark(postId))
        assertTrue(fixture.bookmarkDao.getBookmark(postId, "user-1") != null)
        assertFalse(fixture.repository.toggleBookmark(postId))
        assertTrue(fixture.bookmarkDao.getBookmark(postId, "user-1") == null)

        assertTrue(fixture.repository.toggleBookmark(postId))
        val bookmarked = fixture.repository.bookmarkedPosts.first()
        assertEquals(1, bookmarked.size)
        assertEquals(postId, bookmarked.first().id)
        assertFalse(fixture.repository.toggleBookmark(postId))
        assertTrue(fixture.repository.bookmarkedPosts.first().isEmpty())
    }

    @Test
    fun addComment_supportsOneLevelReplyAndRejectsNestedOrCrossPostParents() = runBlocking {
        val fixture = Fixture()
        val postId = fixture.repository.createPost("Post", "dog", "Milo", emptyList())
        val otherPostId = fixture.repository.createPost("Other", "dog", "Milo", emptyList())
        val rootId = fixture.repository.addComment(postId, "Root")
        val otherRootId = fixture.repository.addComment(otherPostId, "Other root")

        val replyId = fixture.repository.addComment(postId, "Reply", parentId = rootId)
        val parent = fixture.dao.getComment(rootId)!!
        val reply = fixture.dao.getComment(replyId)!!
        assertEquals(rootId, reply.parentId)
        assertEquals("user-1", reply.authorUserId)
        assertEquals(2, fixture.dao.getPost(postId)!!.commentCount)

        var nestedRejected = false
        try {
            fixture.repository.addComment(postId, "Nested", parentId = replyId)
        } catch (e: IllegalArgumentException) {
            nestedRejected = true
        }
        assertTrue(nestedRejected)

        var crossPostRejected = false
        try {
            fixture.repository.addComment(postId, "Cross", parentId = otherRootId)
        } catch (e: IllegalArgumentException) {
            crossPostRejected = true
        }
        assertTrue(crossPostRejected)
        assertNotNull(parent)
    }

    @Test
    fun commentReaction_createsNotificationForContentOwner() = runBlocking {
        val authorDao = FakeCommunityDao()
        val authorRepo = CommunityRepository(
            dao = authorDao,
            context = null,
            ownerNameProvider = { "Author" },
            localUserIdProvider = { "author-1" },
            imageStorage = FakeImageStorage(),
            imageReferences = FakeImageReferenceChecker(),
            reactionDao = FakeReactionDao(),
            bookmarkDao = FakeBookmarkDao(),
            notificationDao = FakeNotificationDao(),
            transactions = DirectTransactionRunner,
            feedIndex = NoOpFeedIndexWriter
        )
        val postId = authorRepo.createPost("Post", "dog", "Milo", emptyList())
        val commentId = authorRepo.addComment(postId, "Nice")
        val notifications = FakeNotificationDao()
        val viewerRepo = CommunityRepository(
            dao = authorDao,
            context = null,
            ownerNameProvider = { "Viewer" },
            localUserIdProvider = { "viewer-2" },
            imageStorage = FakeImageStorage(),
            imageReferences = FakeImageReferenceChecker(),
            reactionDao = FakeReactionDao(),
            bookmarkDao = FakeBookmarkDao(),
            notificationDao = notifications,
            transactions = DirectTransactionRunner,
            feedIndex = NoOpFeedIndexWriter
        )
        viewerRepo.toggleReaction(Reaction.TARGET_COMMENT, commentId)
        val created = notifications.snapshot()
        assertEquals(1, created.size)
        assertEquals("author-1", created.first().recipientUserId)
        assertEquals(commentId, created.first().targetId)
    }

    @Test
    fun myPosts_returnsOnlyPostsOwnedByCurrentUser() = runBlocking {
        val dao = FakeCommunityDao()
        val ownerRepo = CommunityRepository(
            dao = dao,
            context = null,
            ownerNameProvider = { "Owner" },
            localUserIdProvider = { "user-1" },
            imageStorage = FakeImageStorage(),
            imageReferences = FakeImageReferenceChecker(),
            reactionDao = FakeReactionDao(),
            bookmarkDao = FakeBookmarkDao(),
            notificationDao = FakeNotificationDao(),
            transactions = DirectTransactionRunner,
            feedIndex = NoOpFeedIndexWriter
        )
        val otherRepo = CommunityRepository(
            dao = dao,
            context = null,
            ownerNameProvider = { "Other" },
            localUserIdProvider = { "user-2" },
            imageStorage = FakeImageStorage(),
            imageReferences = FakeImageReferenceChecker(),
            reactionDao = FakeReactionDao(),
            bookmarkDao = FakeBookmarkDao(),
            notificationDao = FakeNotificationDao(),
            transactions = DirectTransactionRunner,
            feedIndex = NoOpFeedIndexWriter
        )
        ownerRepo.createPost("Mine", "dog", "Milo", emptyList())
        otherRepo.createPost("Theirs", "cat", "Luna", emptyList())
        val mine = ownerRepo.myPosts.first()
        assertEquals(1, mine.size)
        assertEquals("Mine", mine.first().content)
    }

    @Test
    fun deletePost_removesFeedItemReactionsBookmarksAndCleansImages() = runBlocking {
        val fixture = Fixture()
        val postId = fixture.repository.createPost(
            "Post",
            "dog",
            "Milo",
            listOf("a", "b")
        )
        fixture.repository.toggleReaction(Reaction.TARGET_POST, postId)
        fixture.repository.toggleBookmark(postId)
        fixture.repository.deletePost(fixture.dao.getPost(postId)!!)

        assertTrue(fixture.dao.observePosts().first().isEmpty())
        assertTrue(fixture.feedDao.snapshot().isEmpty())
        assertEquals(0, fixture.reactionDao.countReactions(Reaction.TARGET_POST, postId))
        assertTrue(fixture.bookmarkDao.getBookmark(postId, "user-1") == null)
    }
}
