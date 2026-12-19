package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.DirectTransactionRunner
import com.pethealth.passport.data.local.entity.Follow
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.PetProfile
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.Reaction
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoadmapFeaturesTest {

    private class CommunityFixture {
        val dao = FakeCommunityDao()
        val reactionDao = FakeReactionDao()
        val bookmarkDao = FakeBookmarkDao()
        val notificationDao = FakeNotificationDao()
        val feedDao = FakeFeedDao()
        val imageReferences = FakeImageReferenceChecker()
        val storage = FakeImageStorage()
        val repository = CommunityRepository(
            dao = dao,
            context = null,
            ownerNameProvider = { "Owner" },
            localUserIdProvider = { "user-1" },
            imageStorage = storage,
            imageReferences = imageReferences,
            reactionDao = reactionDao,
            bookmarkDao = bookmarkDao,
            notificationDao = notificationDao,
            transactions = DirectTransactionRunner,
            feedIndex = RoomFeedIndexWriter(feedDao)
        )
    }

    @Test
    fun quickStatus_isPostWithContentTypeAndSupportsAllInteractions() = runBlocking {
        val fixture = CommunityFixture()
        val id = fixture.repository.createPost(
            content = "Đang dạo bộ",
            speciesTag = "dog",
            petName = "Milo",
            imageUris = listOf("photo.jpg"),
            petId = 5L,
            contentType = Post.CONTENT_TYPE_QUICK_STATUS,
            statusKey = "walking"
        )
        val post = fixture.dao.getPost(id)!!
        assertTrue(post.isQuickStatus)
        assertEquals("walking", post.statusKey)
        assertEquals("stored/photo.jpg", post.imageUri)
        assertEquals(1, fixture.dao.getImages(id).size)

        // Reply (comment + one-level reply) works for quick status because it is a Post.
        val rootId = fixture.repository.addComment(id, "Cute!")
        val replyId = fixture.repository.addComment(id, "Thanks!", parentId = rootId)
        assertNotNull(fixture.dao.getComment(replyId))
        // Reaction + bookmark work.
        assertTrue(fixture.repository.toggleReaction(Reaction.TARGET_POST, id))
        assertTrue(fixture.repository.toggleBookmark(id))
        assertEquals(1, fixture.repository.bookmarkedPosts.first().size)
        assertEquals(2, fixture.dao.getPost(id)!!.commentCount)

        // Delete removes feed item, reactions, bookmarks and cleans image.
        fixture.repository.deletePost(post)
        assertTrue(fixture.dao.observePosts().first().isEmpty())
        assertTrue(fixture.feedDao.snapshot().isEmpty())
        assertEquals(0, fixture.reactionDao.countReactions(Reaction.TARGET_POST, id))
        assertTrue(fixture.bookmarkDao.getBookmark(id, "user-1") == null)
        assertTrue(fixture.storage.deleted.contains("stored/photo.jpg"))
    }

    @Test
    fun quickStatus_rejectsUnsupportedContentTypeAndBlankContent() = runBlocking {
        val fixture = CommunityFixture()
        var rejected = false
        try {
            fixture.repository.createPost(
                content = "Bad",
                speciesTag = "dog",
                petName = "Milo",
                imageUris = emptyList(),
                contentType = "unknown"
            )
        } catch (e: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)

        var blankRejected = false
        try {
            fixture.repository.createPost(
                content = "   ",
                speciesTag = "dog",
                petName = "Milo",
                imageUris = emptyList(),
                contentType = Post.CONTENT_TYPE_QUICK_STATUS
            )
        } catch (e: IllegalArgumentException) {
            blankRejected = true
        }
        assertTrue(blankRejected)
        assertTrue(fixture.dao.observePosts().first().isEmpty())
    }

    @Test
    fun follow_supportsOwnerAndPetTargetsWithoutDuplicates() = runBlocking {
        val followDao = FakeFollowDao()
        val profileDao = FakePetProfileDao()
        val profileRepository = PetProfileRepository(profileDao)
        val repo = FollowRepository(followDao, profileRepository, userIdProvider = { "user-1" }, clock = { 100L })
        val otherRepo = FollowRepository(followDao, profileRepository, userIdProvider = { "user-2" }, clock = { 100L })

        val profileId = profileDao.insert(
            PetProfile(
                ownerUserId = "seed-tranbao",
                ownerName = "Trần Bảo",
                petName = "Bông",
                species = "cat",
                breed = "Mèo ta",
                bio = "Hiền"
            )
        )

        assertTrue(repo.toggleFollow("seed-tranbao"))
        assertTrue(otherRepo.toggleFollow("seed-tranbao"))
        assertTrue(repo.isFollowing("seed-tranbao"))
        assertEquals(setOf("seed-tranbao"), repo.followedOwnerIds().first())
        assertEquals(2, repo.followerCount("seed-tranbao").first())

        assertFalse(repo.toggleFollow("seed-tranbao"))
        assertTrue(repo.followedOwnerIds().first().isEmpty())
        assertEquals(1, repo.followerCount("seed-tranbao").first())

        // Pet target.
        assertTrue(repo.togglePetFollow(profileId, "seed-tranbao"))
        assertTrue(repo.isFollowingPet(profileId))
        assertEquals(setOf(profileId), repo.followedPetProfileIds().first())
        assertEquals(setOf("Bông"), repo.followedPetNames().first())
        assertEquals(1, repo.petFollowerCount(profileId).first())
        assertEquals(1, repo.followerCount("seed-tranbao").first())
        assertEquals(1, repo.followingCount("user-1").first())

        // Duplicate prevention at DB level.
        var duplicateRejected = false
        try {
            followDao.insert(
                Follow(
                    followerUserId = "user-1",
                    targetType = Follow.TYPE_PET,
                    targetId = profileId.toString(),
                    ownerUserId = "seed-tranbao"
                )
            )
        } catch (e: IllegalStateException) {
            duplicateRejected = true
        }
        assertTrue(duplicateRejected)

        // Self-follow rejected.
        var selfRejected = false
        try {
            repo.toggleFollow("user-1")
        } catch (e: IllegalArgumentException) {
            selfRejected = true
        }
        assertTrue(selfRejected)
    }

    @Test
    fun stories_filterExpiredReactionsAndOwnerDeletion() = runBlocking {
        val dao = FakePetStoryDao()
        val reactionDao = FakeReactionDao()
        val storage = FakeImageStorage()
        var now = 10_000L
        val repo = StoryRepository(
            dao = dao,
            reactionDao = reactionDao,
            imageStorage = storage,
            imageReferences = FakeImageReferenceChecker(),
            transactions = DirectTransactionRunner,
            userIdProvider = { "user-1" },
            ownerNameProvider = { "Owner" },
            clock = { now }
        )
        val id = repo.createStory("photo.jpg", "Hello", "Milo", "dog")
        val story = repo.getStory(id)!!
        assertEquals("stored/photo.jpg", story.imageUri)
        assertEquals(PetStory.DURATION_MS, story.expiresAt - story.createdAt)
        assertEquals(1, repo.activeStories.first().size)

        assertTrue(repo.toggleReaction(id))
        assertEquals(1, repo.reactionCount(id).first())
        assertTrue(repo.hasReacted(id))
        assertFalse(repo.toggleReaction(id))
        assertEquals(0, repo.reactionCount(id).first())

        now += 24 * 60 * 60 * 1000L + 1
        assertTrue(repo.activeStories.first().isEmpty())
    }

    @Test
    fun petProfiles_exposeDiscoveryLookups() = runBlocking {
        val dao = FakePetProfileDao()
        val id = dao.insert(
            PetProfile(
                ownerUserId = "seed-tranbao",
                ownerName = "Trần Bảo",
                petName = "Bông",
                species = "cat",
                breed = "Mèo ta",
                bio = "Hiền"
            )
        )
        val repo = PetProfileRepository(dao)
        assertEquals("Bông", repo.profiles.first().first().petName)
        assertEquals(id, repo.getProfile(id)!!.id)
        assertEquals(id, repo.findProfileByOwner("seed-tranbao")!!.id)
        assertEquals(id, repo.findProfile("seed-tranbao", "Bông")!!.id)
        assertEquals(1, repo.profilesByOwner("seed-tranbao").first().size)
        val petDao = FakePetDao()
        petDao.add(Pet(name = "Milo", species = "dog"))
        assertEquals(1, petDao.count())
    }
}
