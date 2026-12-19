package com.pethealth.passport.data.remote

import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.Follow
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.PetProfile
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.Reaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteSyncMapperTest {

    private val now = 1_700_000_000_000L

    @Test
    fun postPayload_hasOnlyAllowedKeys_andZeroCounterNotIncluded() {
        val payload = RemoteSyncMapper.postPayload(
            uid = "uid-a",
            authorName = "Alice",
            post = Post(
                id = 1,
                authorName = "Alice",
                petName = "Milo",
                speciesTag = "dog",
                content = "Hello",
                createdAt = now,
                likeCount = 4,
                commentCount = 2
            ),
            imageUris = listOf("file:///a.jpg", "file:///b.jpg"),
            now = now
        )
        val allowed = setOf(
            "authorUid", "authorName", "petName", "speciesTag", "content", "contentType",
            "visibility", "statusKey", "imageUrls", "createdAt", "updatedAt", "likeCount", "commentCount"
        )
        assertTrue(payload.keys.all { it in allowed })
        assertEquals("uid-a", payload["authorUid"])
        assertEquals("public", payload["visibility"])
        assertEquals("post", payload["contentType"])
        assertEquals(listOf("file:///b.jpg", "file:///a.jpg").toSet(), (payload["imageUrls"] as List<*>).toSet())
        assertFalse(payload.containsKey("likeCount"))
        assertFalse(payload.containsKey("commentCount"))
    }

    @Test
    fun postPayload_clampsInvalidEnumsAndLimitsImages() {
        val payload = RemoteSyncMapper.postPayload(
            uid = "uid-a",
            authorName = "A",
            post = Post(
                authorName = "A",
                content = "x",
                contentType = "invalid",
                visibility = "friends",
                createdAt = 0L
            ),
            imageUris = (1..10).map { "img$it" },
            now = now
        )
        assertEquals("post", payload["contentType"])
        assertEquals("public", payload["visibility"])
        assertEquals(now, payload["createdAt"])
        assertEquals(6, (payload["imageUrls"] as List<*>).size)
    }

    @Test
    fun commentPayload_setsNullParentId_forTopLevelAndParentForReply() {
        val comment = Comment(
            id = 2,
            postId = 1,
            parentId = null,
            authorName = "A",
            content = "Nice",
            createdAt = now,
            authorUserId = "local"
        )
        val top = RemoteSyncMapper.commentPayload("uid", "A", comment, null, now)
        assertTrue(top.containsKey("parentId"))
        assertNull(top["parentId"])
        val reply = RemoteSyncMapper.commentPayload("uid", "A", comment, "remote-parent", now)
        assertEquals("remote-parent", reply["parentId"])
    }

    @Test
    fun followDocId_andApplicationDocId_andRequestDocId_areDeterministic() {
        assertEquals(
            "uid-a_OWNER_uid-b",
            RemoteSyncMapper.followDocId("uid-a", Follow.TYPE_OWNER, "uid-b")
        )
        assertEquals(
            "listing1_uid-a",
            RemoteSyncMapper.applicationDocId("listing1", "uid-a")
        )
        assertEquals(
            "event1_uid-a",
            RemoteSyncMapper.requestDocId("event1", "uid-a")
        )
    }

    @Test
    fun petProfilePayload_whitelistsOnlySafeFields() {
        val payload = RemoteSyncMapper.petProfilePayload(
            uid = "uid-a",
            profile = PetProfile(
                id = 1,
                ownerUserId = "local",
                ownerName = "Alice",
                petName = "Milo",
                species = "dog",
                breed = "Corgi",
                bio = "Friendly",
                createdAt = now,
                imageUri = "file:///pet.jpg"
            ),
            now = now
        )
        assertEquals(
            setOf("ownerUid", "ownerName", "petName", "species", "breed", "bio", "createdAt", "imageUrl"),
            payload.keys
        )
        assertFalse(payload.keys.any { it.contains("health", ignoreCase = true) })
    }

    @Test
    fun storyPayload_expiresAtWithin24Hours() {
        val story = PetStory(
            id = 1,
            authorUserId = "local",
            authorName = "Alice",
            imageUri = "file:///s.jpg",
            createdAt = now,
            expiresAt = now + 999_999_999L
        )
        val payload = RemoteSyncMapper.storyPayload("uid", story, now)
        assertEquals(now, payload["createdAt"])
        assertEquals(now + PetStory.DURATION_MS, payload["expiresAt"])
    }

    @Test
    fun eventPayload_containsSafeFields_andValidEnums() {
        val payload = RemoteSyncMapper.eventPayload(
            uid = "uid-a",
            event = Meetup(
                id = 1,
                hostPetId = 1,
                ownerId = "local",
                title = "Walk",
                description = "Park",
                activity = "bad",
                placeName = "Park",
                startAt = now + 10_000L,
                status = "unknown",
                createdAt = now,
                eventType = "bad-type"
            ),
            hostPetRemoteId = "pet-remote",
            now = now
        )
        assertEquals("other", payload["activity"])
        assertEquals("open", payload["status"])
        assertEquals("meetup", payload["eventType"])
        assertEquals("pet-remote", payload["hostPetId"])
        assertEquals("uid-a", payload["ownerUid"])
    }

    @Test
    fun domainPayloads_doNotExposePrivateHealthFields() {
        val petPayload = RemoteSyncMapper.petPayload(
            uid = "uid-a",
            pet = Pet(
                id = 1,
                name = "Milo",
                species = "dog",
                notes = "private medical note",
                microchip = "chip-123",
                ownerPhone = "0123",
                createdAt = now
            ),
            now = now
        )
        assertFalse(petPayload.containsKey("notes"))
        assertFalse(petPayload.containsKey("microchip"))
        assertFalse(petPayload.containsKey("ownerPhone"))

        val listing = RemoteSyncMapper.adoptionListingPayload(
            uid = "uid-a",
            listing = AdoptionListing(
                creatorUserId = "local",
                creatorName = "Alice",
                title = "Adopt",
                petName = "Milo",
                species = "dog",
                description = "Friendly",
                createdAt = now,
                updatedAt = now
            ),
            now = now
        )
        assertFalse(listing.containsKey("petId"))
        assertEquals("available", listing["status"])
    }

    @Test
    fun applicationAndReportPayloads_haveValidStatusAndImmutableFields() {
        val application = RemoteSyncMapper.applicationPayload(
            applicantUid = "uid-a",
            listingRemoteId = "listing-1",
            listingOwnerUid = "uid-owner",
            application = AdoptionApplication(
                listingId = 1,
                applicantUserId = "local",
                applicantName = "Alice",
                status = "weird",
                createdAt = now,
                updatedAt = now
            ),
            now = now
        )
        assertEquals("pending", application["status"])
        assertEquals("listing-1", application["listingId"])
        assertEquals("uid-a", application["applicantUid"])
        assertEquals("uid-owner", application["ownerUid"])

        val report = RemoteSyncMapper.lostFoundReportPayload(
            uid = "uid-a",
            report = LostFoundReport(
                kind = "wrong",
                creatorUserId = "local",
                petName = "Milo",
                species = "dog",
                location = "Park",
                description = "Lost",
                status = "unknown",
                createdAt = now,
                updatedAt = now
            ),
            now = now
        )
        assertEquals("lost", report["kind"])
        assertEquals("active", report["status"])
        assertFalse(report.containsKey("petId"))
    }

    @Test
    fun reactionAndInterestPayloads_matchRules() {
        val reaction = RemoteSyncMapper.reactionPayload(
            "uid-a",
            Reaction(
                id = 1,
                targetType = Reaction.TARGET_POST,
                targetId = 4,
                userId = "local",
                type = Reaction.TYPE_LIKE,
                createdAt = now
            ),
            now
        )
        assertEquals(setOf("userId", "type", "createdAt"), reaction.keys)
        assertEquals("like", reaction["type"])

        val interest = RemoteSyncMapper.interestPayload(
            "uid-a",
            MeetupInterest(
                meetupId = 1,
                userId = "local",
                status = "bad",
                createdAt = now,
                updatedAt = now,
                petId = null
            ),
            petRemoteId = null,
            now = now
        )
        assertEquals("attending", interest["status"])
        assertFalse(interest.containsKey("petId"))
    }

    @Test
    fun demoIdsAreSkippedByMapperPolicy() {
        assertTrue(RemoteSyncMapper.isDemoId("seed-user-1"))
        assertFalse(RemoteSyncMapper.isDemoId("uid-real"))
        assertFalse(RemoteSyncMapper.isDemoId(null))
    }
}
