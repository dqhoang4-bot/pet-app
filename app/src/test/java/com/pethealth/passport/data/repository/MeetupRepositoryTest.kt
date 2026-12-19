package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.entity.Pet
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeetupRepositoryTest {

    private val now = 10_000_000L
    private val host = "host-user"
    private val guest = "guest-user"
    private val petDao = FakePetDao()
    private val dao = FakeMeetupDao()
    private var clock = now

    private fun repo(user: String): MeetupRepository = MeetupRepository(
        dao = dao,
        petDao = petDao,
        transactions = FakeTransactionRunner(),
        userIdProvider = { user },
        clock = { clock }
    )

    private fun addPet(name: String = "Milo"): Long =
        petDao.add(Pet(name = name, species = "dog"))

    private fun <T> assertMeetupError(result: Result<T>, error: MeetupError) {
        assertTrue(result.isFailure)
        assertEquals(error, (result.exceptionOrNull() as MeetupException).error)
    }

    private suspend fun createMeetup(
        user: String = host,
        petId: Long,
        maxParticipants: Int? = null,
        startAt: Long = now + 10_000
    ): Long = repo(user).createMeetup(
        hostPetId = petId,
        title = "Park walk",
        description = "Friendly dogs welcome",
        activity = Meetup.ACTIVITY_WALK,
        placeName = "Central Park",
        latitude = null,
        longitude = null,
        startAt = startAt,
        endAt = null,
        maxParticipants = maxParticipants
    ).getOrThrow()

    @Test
    fun createMeetup_validatesFieldsAndStoresOpenStatus() = runBlocking {
        val petId = addPet()
        val id = createMeetup(petId = petId)
        val meetup = dao.getMeetup(id)!!
        assertEquals(host, meetup.ownerId)
        assertEquals(petId, meetup.hostPetId)
        assertEquals(Meetup.STATUS_OPEN, meetup.status)

        assertMeetupError(
            repo(host).createMeetup(petId, " ", "", Meetup.ACTIVITY_WALK, "Park", null, null, now + 10, null, null),
            MeetupError.TITLE_REQUIRED
        )
        assertMeetupError(
            repo(host).createMeetup(petId, "Walk", "", Meetup.ACTIVITY_WALK, " ", null, null, now + 10, null, null),
            MeetupError.PLACE_REQUIRED
        )
        assertMeetupError(
            repo(host).createMeetup(petId, "Walk", "", Meetup.ACTIVITY_WALK, "Park", null, null, now, null, null),
            MeetupError.INVALID_TIME
        )
        assertMeetupError(
            repo(host).createMeetup(petId, "Walk", "", Meetup.ACTIVITY_WALK, "Park", null, null, now + 10, now + 5, null),
            MeetupError.INVALID_TIME
        )
        assertMeetupError(
            repo(host).createMeetup(petId, "Walk", "", Meetup.ACTIVITY_WALK, "Park", null, null, now + 10, null, 0),
            MeetupError.INVALID_MAX_PARTICIPANTS
        )
        assertMeetupError(
            repo(host).createMeetup(999L, "Walk", "", Meetup.ACTIVITY_WALK, "Park", null, null, now + 10, null, null),
            MeetupError.PET_NOT_FOUND
        )
    }

    @Test
    fun createMeetup_defaultsToWalkActivity() = runBlocking {
        val petId = addPet()
        val id = repo(host).createMeetup(
            hostPetId = petId,
            title = "Morning walk",
            description = "",
            placeName = "Central Park",
            latitude = null,
            longitude = null,
            startAt = now + 10_000,
            endAt = null,
            maxParticipants = null
        ).getOrThrow()

        assertEquals(Meetup.ACTIVITY_WALK, dao.getMeetup(id)!!.activity)
        assertEquals(Meetup.ACTIVITIES.first(), Meetup.DEFAULT_ACTIVITY)
    }

    @Test
    fun requestJoin_ownerCannotJoinAndDuplicateIsRejected() = runBlocking {
        val hostPet = addPet("Milo")
        val guestPet = addPet("Luna")
        val meetupId = createMeetup(petId = hostPet)

        assertMeetupError(repo(host).requestJoin(meetupId, hostPet, ""), MeetupError.OWN_MEETUP)

        val requestId = repo(guest).requestJoin(meetupId, guestPet, "Hello").getOrThrow()
        val request = dao.getRequest(requestId)!!
        assertEquals(MeetupRequest.STATUS_PENDING, request.status)
        assertEquals(guest, request.requesterId)

        assertMeetupError(repo(guest).requestJoin(meetupId, guestPet, ""), MeetupError.ALREADY_REQUESTED)
    }

    @Test
    fun acceptRequest_onlyHostAndRespectsCapacity() = runBlocking {
        val hostPet = addPet("Milo")
        val petA = addPet("Luna")
        val petB = addPet("Bong")
        val meetupId = createMeetup(petId = hostPet, maxParticipants = 1)

        val requestA = repo("guest-a").requestJoin(meetupId, petA, "A").getOrThrow()
        val requestB = repo("guest-b").requestJoin(meetupId, petB, "B").getOrThrow()

        assertMeetupError(repo(guest).respondToRequest(requestA, true), MeetupError.NOT_OWNER)

        assertTrue(repo(host).respondToRequest(requestA, true).isSuccess)
        assertEquals(MeetupRequest.STATUS_ACCEPTED, dao.getRequest(requestA)!!.status)
        assertEquals(Meetup.STATUS_FULL, dao.getMeetup(meetupId)!!.status)

        assertMeetupError(
            repo(host).respondToRequest(requestB, true),
            MeetupError.MEETUP_FULL
        )
        assertEquals(MeetupRequest.STATUS_PENDING, dao.getRequest(requestB)!!.status)

        assertMeetupError(
            repo(host).respondToRequest(requestA, false),
            MeetupError.REQUEST_NOT_PENDING
        )
    }

    @Test
    fun requestJoin_rejectedWhenMeetupFullOrClosed() = runBlocking {
        val hostPet = addPet("Milo")
        val petA = addPet("Luna")
        val petB = addPet("Bong")
        val petC = addPet("Kit")
        val meetupId = createMeetup(petId = hostPet, maxParticipants = 1)

        val requestA = repo("guest-a").requestJoin(meetupId, petA, "").getOrThrow()
        repo(host).respondToRequest(requestA, true)

        assertMeetupError(
            repo("guest-b").requestJoin(meetupId, petB, ""),
            MeetupError.MEETUP_FULL
        )

        val otherMeetup = createMeetup(petId = hostPet)
        assertTrue(repo(host).cancelMeetup(otherMeetup).isSuccess)
        assertMeetupError(
            repo("guest-c").requestJoin(otherMeetup, petC, ""),
            MeetupError.MEETUP_CLOSED
        )
    }

    @Test
    fun rejectRequest_updatesStatus() = runBlocking {
        val hostPet = addPet("Milo")
        val guestPet = addPet("Luna")
        val meetupId = createMeetup(petId = hostPet)
        val requestId = repo(guest).requestJoin(meetupId, guestPet, "").getOrThrow()

        assertTrue(repo(host).respondToRequest(requestId, false).isSuccess)
        val request = dao.getRequest(requestId)!!
        assertEquals(MeetupRequest.STATUS_REJECTED, request.status)
        assertEquals(now, request.respondedAt)
    }

    @Test
    fun cancelRequest_onlyRequesterAndOnlyPending() = runBlocking {
        val hostPet = addPet("Milo")
        val guestPet = addPet("Luna")
        val meetupId = createMeetup(petId = hostPet)
        val requestId = repo(guest).requestJoin(meetupId, guestPet, "").getOrThrow()

        assertMeetupError(repo(host).cancelRequest(requestId), MeetupError.NOT_REQUESTER)
        assertTrue(repo(guest).cancelRequest(requestId).isSuccess)
        assertEquals(MeetupRequest.STATUS_CANCELLED, dao.getRequest(requestId)!!.status)
        assertMeetupError(repo(guest).cancelRequest(requestId), MeetupError.REQUEST_NOT_PENDING)
    }

    @Test
    fun cancelMeetup_onlyOwnerAndRejectsPendingRequests() = runBlocking {
        val hostPet = addPet("Milo")
        val guestPet = addPet("Luna")
        val meetupId = createMeetup(petId = hostPet)
        val requestId = repo(guest).requestJoin(meetupId, guestPet, "").getOrThrow()

        assertMeetupError(repo(guest).cancelMeetup(meetupId), MeetupError.NOT_OWNER)
        assertTrue(repo(host).cancelMeetup(meetupId).isSuccess)
        assertEquals(Meetup.STATUS_CANCELLED, dao.getMeetup(meetupId)!!.status)
        assertEquals(MeetupRequest.STATUS_REJECTED, dao.getRequest(requestId)!!.status)
        assertMeetupError(repo(host).cancelMeetup(meetupId), MeetupError.MEETUP_CLOSED)
    }

    @Test
    fun completePastMeetups_marksExpiredOpenMeetupsCompleted() = runBlocking {
        val petId = addPet()
        val meetupId = createMeetup(petId = petId, startAt = now + 1_000)
        assertEquals(0, repo(host).completePastMeetups())
        clock = now + 2_000
        assertEquals(1, repo(host).completePastMeetups())
        assertEquals(Meetup.STATUS_COMPLETED, dao.getMeetup(meetupId)!!.status)
    }
}
