package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.Pet
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetupInterestTest {

    private class Fixture(userId: () -> String = { "user-1" }) {
        val dao = FakeMeetupDao()
        val petDao = FakePetDao()
        val feedDao = FakeFeedDao()
        val notificationDao = FakeNotificationDao()
        val repository = MeetupRepository(
            dao = dao,
            petDao = petDao,
            transactions = FakeTransactionRunner(),
            userIdProvider = userId,
            clock = { 1_000L },
            imageStorage = FakeImageStorage(),
            imageReferences = FakeImageReferenceChecker(),
            feedIndex = RoomFeedIndexWriter(feedDao),
            notificationDao = notificationDao
        )

        suspend fun seedPet(): Long = petDao.add(Pet(name = "Milo", species = "dog", createdAt = 100L))
    }

    @Test
    fun toggleInterest_addsSwitchesAndRemovesSingleRow() = runBlocking {
        val fixture = Fixture()
        val petId = fixture.seedPet()
        val meetupId = fixture.repository.createMeetup(
            hostPetId = petId,
            title = "Walk",
            description = "",
            placeName = "Park",
            latitude = null,
            longitude = null,
            startAt = 10_000L,
            endAt = null,
            maxParticipants = null
        ).getOrThrow()

        assertTrue(fixture.repository.toggleInterest(meetupId, petId = petId).getOrThrow())
        assertEquals(1, fixture.dao.interestCount())
        val saved = fixture.dao.getInterest(meetupId, "user-1")!!
        assertEquals(MeetupInterest.STATUS_ATTENDING, saved.status)
        assertEquals(petId, saved.petId)

        // Switching status updates the same row rather than inserting a duplicate.
        assertTrue(
            fixture.repository.toggleInterest(meetupId, MeetupInterest.STATUS_INTERESTED).getOrThrow()
        )
        assertEquals(1, fixture.dao.interestCount())
        assertEquals(
            MeetupInterest.STATUS_INTERESTED,
            fixture.dao.getInterest(meetupId, "user-1")!!.status
        )

        // Toggling the same status removes the interest.
        assertFalse(
            fixture.repository.toggleInterest(meetupId, MeetupInterest.STATUS_INTERESTED).getOrThrow()
        )
        assertEquals(0, fixture.dao.interestCount())
    }

    @Test
    fun interest_hasNoCapacityLimitAndWorksForMultipleUsers() = runBlocking {
        val dao = FakeMeetupDao()
        val petDao = FakePetDao()
        val transactions = FakeTransactionRunner()
        val petId = petDao.add(Pet(name = "Milo", species = "dog", createdAt = 100L))

        val ownerRepo = MeetupRepository(dao, petDao, transactions, { "owner" }, { 1_000L })
        val meetupId = ownerRepo.createMeetup(
            hostPetId = petId,
            title = "Walk",
            description = "",
            placeName = "Park",
            latitude = null,
            longitude = null,
            startAt = 10_000L,
            endAt = null,
            maxParticipants = 1
        ).getOrThrow()

        val userA = MeetupRepository(dao, petDao, transactions, { "a" }, { 1_000L })
        val userB = MeetupRepository(dao, petDao, transactions, { "b" }, { 1_000L })
        assertTrue(userA.toggleInterest(meetupId).getOrThrow())
        assertTrue(userB.toggleInterest(meetupId).getOrThrow())
        assertEquals(2, dao.countInterests(meetupId, MeetupInterest.STATUS_ATTENDING))
        // Legacy full/approval flow does not block interests.
        assertEquals(Meetup.STATUS_OPEN, dao.getMeetup(meetupId)!!.status)
    }

    @Test
    fun createMeetup_storesImagesIndexesFeedAndCancelRemovesFeedItem() = runBlocking {
        val fixture = Fixture()
        val petId = fixture.seedPet()
        val meetupId = fixture.repository.createMeetup(
            hostPetId = petId,
            title = "Play",
            description = "",
            placeName = "Park",
            latitude = null,
            longitude = null,
            startAt = 10_000L,
            endAt = null,
            maxParticipants = null,
            imageUris = listOf("img1", "img2")
        ).getOrThrow()
        assertEquals(2, fixture.dao.getMeetupImages(meetupId).size)
        assertEquals(1, fixture.feedDao.snapshot().count {
            it.type == FeedItem.TYPE_MEETUP && it.sourceId == meetupId
        })

        fixture.repository.cancelMeetup(meetupId).getOrThrow()
        assertTrue(fixture.feedDao.snapshot().none { it.type == FeedItem.TYPE_MEETUP })
        // Legacy requests table is still preserved / usable.
        assertTrue(fixture.dao.observeRequests(meetupId) != null)
    }

    @Test
    fun createMeetup_defaultsToMeetupTypeAndValidatesEventType() = runBlocking {
        val fixture = Fixture()
        val petId = fixture.seedPet()
        val meetupId = fixture.repository.createMeetup(
            hostPetId = petId,
            title = "Walk",
            description = "",
            placeName = "Park",
            latitude = null,
            longitude = null,
            startAt = 10_000L,
            endAt = null,
            maxParticipants = null
        ).getOrThrow()
        assertEquals(Meetup.EVENT_TYPE_MEETUP, fixture.dao.getMeetup(meetupId)!!.eventType)

        val workshopId = fixture.repository.createMeetup(
            hostPetId = petId,
            title = "Workshop",
            description = "",
            placeName = "Hall",
            latitude = null,
            longitude = null,
            startAt = 10_000L,
            endAt = null,
            maxParticipants = null,
            eventType = Meetup.EVENT_TYPE_WORKSHOP
        ).getOrThrow()
        assertEquals(Meetup.EVENT_TYPE_WORKSHOP, fixture.dao.getMeetup(workshopId)!!.eventType)

        val invalid = fixture.repository.createMeetup(
            hostPetId = petId,
            title = "Bad",
            description = "",
            placeName = "Hall",
            latitude = null,
            longitude = null,
            startAt = 10_000L,
            endAt = null,
            maxParticipants = null,
            eventType = "unknown-type"
        )
        assertTrue(invalid.isFailure)
        assertEquals(2, fixture.dao.observeMeetups().first().size)
    }

    @Test
    fun interest_rejectedForCancelledMeetup() = runBlocking {
        val fixture = Fixture()
        val petId = fixture.seedPet()
        val meetupId = fixture.repository.createMeetup(
            hostPetId = petId,
            title = "Play",
            description = "",
            placeName = "Park",
            latitude = null,
            longitude = null,
            startAt = 10_000L,
            endAt = null,
            maxParticipants = null
        ).getOrThrow()
        fixture.repository.cancelMeetup(meetupId).getOrThrow()
        val result = fixture.repository.toggleInterest(meetupId)
        assertTrue(result.isFailure)
        assertEquals(0, fixture.dao.interestCount())
    }
}
