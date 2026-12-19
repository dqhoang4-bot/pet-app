package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.DirectTransactionRunner
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.Pet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRepositoryTest {

    private class Fixture {
        val feedDao = FakeFeedDao()
        val communityDao = FakeCommunityDao()
        val petDao = FakePetDao()
        val meetupDao = FakeMeetupDao()
        val adoptionDao = FakeAdoptionDao()
        val lostFoundDao = FakeLostFoundDao()
        val feedIndex = RoomFeedIndexWriter(feedDao)
        val imageStorage = FakeImageStorage()

        val communityRepository = CommunityRepository(
            dao = communityDao,
            context = null,
            ownerNameProvider = { "Owner" },
            localUserIdProvider = { "user-1" },
            imageStorage = imageStorage,
            imageReferences = FakeImageReferenceChecker(),
            reactionDao = FakeReactionDao(),
            bookmarkDao = FakeBookmarkDao(),
            notificationDao = FakeNotificationDao(),
            transactions = DirectTransactionRunner,
            feedIndex = feedIndex
        )
        val meetupRepository = MeetupRepository(
            dao = meetupDao,
            petDao = petDao,
            transactions = DirectTransactionRunner,
            userIdProvider = { "user-1" },
            clock = { 1_000L },
            imageStorage = imageStorage,
            imageReferences = FakeImageReferenceChecker(),
            feedIndex = feedIndex
        )
        val adoptionRepository = AdoptionRepository(
            dao = adoptionDao,
            imageStorage = imageStorage,
            imageReferences = FakeImageReferenceChecker(),
            transactions = DirectTransactionRunner,
            localUserIdProvider = { "user-1" },
            displayNameProvider = { "Owner" },
            feedIndex = feedIndex
        )
        val lostFoundRepository = LostFoundRepository(
            dao = lostFoundDao,
            imageStorage = imageStorage,
            imageReferences = FakeImageReferenceChecker(),
            localUserIdProvider = { "user-1" },
            displayNameProvider = { "Owner" },
            transactions = DirectTransactionRunner,
            feedIndex = feedIndex
        )
        val feedRepository = FeedRepository(
            feedDao = feedDao,
            communityRepository = communityRepository,
            meetupRepository = meetupRepository,
            adoptionRepository = adoptionRepository,
            lostFoundRepository = lostFoundRepository,
            currentUserId = { "user-1" }
        )

        suspend fun seedPet(): Long = petDao.add(
            Pet(name = "Milo", species = "dog", createdAt = 100L)
        )
    }

    @Test
    fun feed_aggregatesAllSourceTypesNewestFirst() = runBlocking {
        val fixture = Fixture()
        val petId = fixture.seedPet()
        fixture.communityRepository.createPost("Post", "dog", "Milo", emptyList())
        fixture.meetupRepository.createMeetup(
            hostPetId = petId,
            title = "Walk",
            description = "",
            placeName = "Park",
            latitude = null,
            longitude = null,
            startAt = 5_000L,
            endAt = null,
            maxParticipants = null
        ).getOrThrow()
        fixture.adoptionRepository.createListing(
            AdoptionListing(
                creatorUserId = "user-1",
                creatorName = "Owner",
                title = "Adopt",
                petName = "Luna",
                species = "cat",
                description = "Cute"
            )
        )
        fixture.lostFoundRepository.createReport(
            LostFoundReport(
                kind = LostFoundReport.KIND_LOST,
                creatorUserId = "user-1",
                petName = "Milo",
                species = "dog",
                location = "Park",
                description = "Lost"
            )
        )

        val entries = fixture.feedRepository.observeFeed().first()
        assertEquals(4, entries.size)
        assertEquals(
            setOf(
                FeedItem.TYPE_POST,
                FeedItem.TYPE_MEETUP,
                FeedItem.TYPE_ADOPTION,
                FeedItem.TYPE_LOST
            ),
            entries.map { it.type }.toSet()
        )
        // Newest first by createdAt
        val times = entries.map { it.createdAt }
        assertEquals(times.sortedDescending(), times)

        val onlyAdoption = fixture.feedRepository
            .observeFeed(setOf(FeedItem.TYPE_ADOPTION))
            .first()
        assertEquals(1, onlyAdoption.size)
        assertEquals(FeedItem.TYPE_ADOPTION, onlyAdoption.first().type)
    }

    @Test
    fun feed_duplicateFeedItemIsPrevented() = runBlocking {
        val fixture = Fixture()
        val postId = fixture.communityRepository.createPost("Post", "dog", "Milo", emptyList())
        val inserted = fixture.feedDao.insertIgnore(
            FeedItem(
                type = FeedItem.TYPE_POST,
                sourceId = postId,
                createdAt = 123L
            )
        )
        assertEquals(-1L, inserted)
        assertEquals(
            1,
            fixture.feedDao.snapshot().count {
                it.type == FeedItem.TYPE_POST && it.sourceId == postId
            }
        )
    }

    @Test
    fun feed_statusChangesRemoveAdoptionAndLostFoundCards() = runBlocking {
        val fixture = Fixture()
        val listingId = fixture.adoptionRepository.createListing(
            AdoptionListing(
                creatorUserId = "user-1",
                creatorName = "Owner",
                title = "Adopt",
                petName = "Luna",
                species = "cat",
                description = "Cute"
            )
        )
        val reportId = fixture.lostFoundRepository.createReport(
            LostFoundReport(
                kind = LostFoundReport.KIND_FOUND,
                creatorUserId = "user-1",
                petName = "Bun",
                species = "cat",
                location = "Street",
                description = "Found"
            )
        )
        assertEquals(2, fixture.feedRepository.observeFeed().first().size)

        fixture.adoptionRepository.closeListing(listingId)
        fixture.lostFoundRepository.markReunited(reportId)
        assertTrue(fixture.feedRepository.observeFeed().first().isEmpty())
    }

    @Test
    fun communityTypes_excludeMeetupCards() = runBlocking {
        val fixture = Fixture()
        val petId = fixture.seedPet()
        fixture.communityRepository.createPost("Post", "dog", "Milo", emptyList())
        fixture.meetupRepository.createMeetup(
            hostPetId = petId,
            title = "Walk",
            description = "",
            placeName = "Park",
            latitude = null,
            longitude = null,
            startAt = 5_000L,
            endAt = null,
            maxParticipants = null
        ).getOrThrow()

        val communityFeed = fixture.feedRepository
            .observeFeed(FeedRepository.COMMUNITY_TYPES)
            .first()
        assertEquals(1, communityFeed.size)
        assertEquals(FeedItem.TYPE_POST, communityFeed.first().type)
        // Full feed can still resolve the legacy meetup entry.
        assertEquals(2, fixture.feedRepository.observeFeed().first().size)
    }

    @Test
    fun feed_excludesOrphanFeedItemsAndPrivatePostsOfOtherUsers() = runBlocking {
        val fixture = Fixture()
        fixture.feedDao.insertIgnore(
            FeedItem(type = FeedItem.TYPE_POST, sourceId = 999L, createdAt = 50L)
        )
        assertEquals(0, fixture.feedRepository.observeFeed().first().size)

        val privateRepo = CommunityRepository(
            dao = fixture.communityDao,
            context = null,
            ownerNameProvider = { "Other" },
            localUserIdProvider = { "other-user" },
            imageStorage = fixture.imageStorage,
            imageReferences = FakeImageReferenceChecker(),
            reactionDao = FakeReactionDao(),
            bookmarkDao = FakeBookmarkDao(),
            notificationDao = FakeNotificationDao(),
            transactions = DirectTransactionRunner,
            feedIndex = fixture.feedIndex
        )
        privateRepo.createPost(
            content = "Secret",
            speciesTag = "dog",
            petName = "Milo",
            imageUris = emptyList(),
            visibility = "private"
        )
        assertFalse(fixture.feedRepository.observeFeed().first().any { it.post?.content == "Secret" })
        // Same user sees their own private post.
        val ownPrivateRepo = CommunityRepository(
            dao = fixture.communityDao,
            context = null,
            ownerNameProvider = { "Owner" },
            localUserIdProvider = { "user-1" },
            imageStorage = fixture.imageStorage,
            imageReferences = FakeImageReferenceChecker(),
            reactionDao = FakeReactionDao(),
            bookmarkDao = FakeBookmarkDao(),
            notificationDao = FakeNotificationDao(),
            transactions = DirectTransactionRunner,
            feedIndex = fixture.feedIndex
        )
        ownPrivateRepo.createPost(
            content = "My secret",
            speciesTag = "dog",
            petName = "Milo",
            imageUris = emptyList(),
            visibility = "private"
        )
        assertTrue(fixture.feedRepository.observeFeed().first().any { it.post?.content == "My secret" })
    }
}
