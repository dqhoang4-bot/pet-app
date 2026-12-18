package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertThrows
import org.junit.Test

class AdoptionRepositoryTest {
    @Test
    fun checksListingOwnershipUsingLocalUserId() = runBlocking {
        val dao = FakeAdoptionDao()
        var currentUserId = "owner"
        val repository = AdoptionRepository(
            dao,
            unusedImageStore(),
            { currentUserId },
            { "Owner" }
        )
        val listingId = repository.createListing(newListing())

        assertTrue(repository.isOwnerOfListing(listingId))
        currentUserId = "other-user"
        assertFalse(repository.isOwnerOfListing(listingId))
        assertFalse(repository.isOwnerOfListing(Long.MAX_VALUE))
    }

    @Test
    fun createAndEditListingUsesCurrentIdentityAndPreservesOwnership() = runBlocking {
        val dao = FakeAdoptionDao()
        var currentUserId = "owner-1"
        var displayName = "Owner"
        val repository = AdoptionRepository(
            dao,
            unusedImageStore(),
            { currentUserId },
            { displayName }
        )

        val listingId = repository.createListing(
            newListing().copy(imageUri = "file:///tmp/adoption.jpg"),
            now = 100L
        )
        val created = repository.getListing(listingId)
        assertEquals("owner-1", created.creatorUserId)
        assertEquals("Owner", created.creatorName)
        assertEquals(AdoptionListing.STATUS_AVAILABLE, created.status)
        assertEquals(100L, created.createdAt)
        assertEquals("/tmp/adoption.jpg", created.imageUri)

        currentUserId = "owner-1"
        displayName = "Changed name"
        repository.updateListing(
            created.copy(title = "Updated title", imageUri = "file:///tmp/adoption-updated.jpg"),
            now = 200L
        )

        val updated = repository.getListing(listingId)
        assertEquals("Updated title", updated.title)
        assertEquals("owner-1", updated.creatorUserId)
        assertEquals("Owner", updated.creatorName)
        assertEquals(100L, updated.createdAt)
        assertEquals(200L, updated.updatedAt)
        assertEquals(AdoptionListing.STATUS_AVAILABLE, updated.status)
        assertEquals("/tmp/adoption-updated.jpg", updated.imageUri)
    }

    @Test
    fun appliesSuccessfullyButRejectsOwnAndUnavailableListings() = runBlocking {
        val dao = FakeAdoptionDao()
        var currentUserId = "owner"
        val repository = AdoptionRepository(
            dao,
            unusedImageStore(),
            { currentUserId },
            { "Display name" }
        )
        val ownListingId = repository.createListing(newListing(), now = 10L)

        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.applyForAdoption(ownListingId) }
        }

        currentUserId = "applicant"
        val applicationId = repository.applyForAdoption(
            ownListingId,
            contactPhone = " 123 ",
            message = " Interested ",
            now = 20L
        )
        val application = dao.getApplication(applicationId)!!
        assertEquals("applicant", application.applicantUserId)
        assertEquals("Display name", application.applicantName)
        assertEquals("123", application.contactPhone)
        assertEquals("Interested", application.message)

        for (status in listOf(AdoptionListing.STATUS_ADOPTED, AdoptionListing.STATUS_CLOSED)) {
            val listingId = dao.insertListing(
                newListing().copy(creatorUserId = "another-owner", status = status)
            )
            assertThrows(IllegalStateException::class.java) {
                runBlocking { repository.applyForAdoption(listingId) }
            }
        }
    }

    @Test
    fun acceptingApplicationAdoptsListingAndRejectsOtherPendingApplications() = runBlocking {
        val dao = FakeAdoptionDao()
        val repository = AdoptionRepository(dao, unusedImageStore(), { "owner" }, { "Owner" })
        val listingId = repository.createListing(newListing(), now = 1L)
        val acceptedId = dao.insertApplication(application(listingId, "applicant-1"))
        val rejectedId = dao.insertApplication(application(listingId, "applicant-2"))
        val alreadyRejectedId = dao.insertApplication(
            application(listingId, "applicant-3").copy(
                status = AdoptionApplication.STATUS_REJECTED
            )
        )

        repository.acceptApplication(listingId, acceptedId, now = 500L)

        assertEquals(AdoptionListing.STATUS_ADOPTED, repository.getListing(listingId).status)
        assertEquals(
            AdoptionApplication.STATUS_ACCEPTED,
            dao.getApplication(acceptedId)!!.status
        )
        assertEquals(
            AdoptionApplication.STATUS_REJECTED,
            dao.getApplication(rejectedId)!!.status
        )
        assertEquals(
            AdoptionApplication.STATUS_REJECTED,
            dao.getApplication(alreadyRejectedId)!!.status
        )
        assertEquals(500L, dao.getApplication(rejectedId)!!.updatedAt)
    }

    @Test
    fun rejectCancelAndListingMutationsEnforceOwnership() = runBlocking {
        val dao = FakeAdoptionDao()
        var currentUserId = "owner"
        val repository = AdoptionRepository(
            dao,
            unusedImageStore(),
            { currentUserId },
            { "Name" }
        )
        val listingId = repository.createListing(newListing(), now = 1L)
        val rejectedId = dao.insertApplication(application(listingId, "applicant-1"))
        val cancelledId = dao.insertApplication(application(listingId, "applicant-2"))

        currentUserId = "not-owner"
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.updateListing(repository.getListing(listingId)) }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.deleteListing(listingId) }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.rejectApplication(listingId, rejectedId) }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.acceptApplication(listingId, rejectedId) }
        }

        currentUserId = "owner"
        repository.rejectApplication(listingId, rejectedId, now = 20L)
        assertEquals(
            AdoptionApplication.STATUS_REJECTED,
            dao.getApplication(rejectedId)!!.status
        )

        currentUserId = "applicant-1"
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.cancelApplication(cancelledId) }
        }
        currentUserId = "applicant-2"
        repository.cancelApplication(cancelledId, now = 30L)
        assertEquals(
            AdoptionApplication.STATUS_CANCELLED,
            dao.getApplication(cancelledId)!!.status
        )

        currentUserId = "owner"
        repository.closeListing(listingId, now = 40L)
        assertEquals(AdoptionListing.STATUS_CLOSED, repository.getListing(listingId).status)
        repository.deleteListing(listingId)
        assertThrows(NoSuchElementException::class.java) {
            runBlocking { repository.getListing(listingId) }
        }
        Unit
    }

    @Test
    fun exposesListingsAndApplicationsAsFlows() = runBlocking {
        val dao = FakeAdoptionDao()
        var currentUserId = "owner"
        val repository = AdoptionRepository(
            dao,
            unusedImageStore(),
            { currentUserId },
            { "Owner" }
        )
        val listingId = repository.createListing(newListing(), now = 1L)
        val applicationId = dao.insertApplication(application(listingId, "applicant"))
        currentUserId = "applicant"

        assertEquals(listOf(listingId), repository.listings.first().map { it.id })
        assertEquals(listingId, repository.observeListing(listingId).first()!!.id)
        assertEquals(
            listOf(applicationId),
            repository.observeApplications(listingId).first().map { it.id }
        )
        assertEquals(
            listOf(applicationId),
            repository.observeMyApplications().first().map { it.id }
        )
    }

    private fun newListing() = AdoptionListing(
        creatorUserId = "ignored",
        creatorName = "Ignored",
        title = "Adoption listing",
        petName = "Milo",
        species = "dog",
        description = "Friendly dog"
    )

    private fun application(listingId: Long, applicantId: String) = AdoptionApplication(
        listingId = listingId,
        applicantUserId = applicantId,
        applicantName = applicantId
    )
}
