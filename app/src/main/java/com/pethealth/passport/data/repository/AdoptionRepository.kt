package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.AdoptionDao
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.util.ImageStore
import kotlinx.coroutines.flow.Flow

class AdoptionRepository(
    private val dao: AdoptionDao,
    private val imageStore: ImageStore,
    private val localUserIdProvider: () -> String,
    private val displayNameProvider: () -> String
) {
    val listings: Flow<List<AdoptionListing>> = dao.observeListings()

    fun observeListing(id: Long): Flow<AdoptionListing?> = dao.observeListing(id)

    fun observeApplications(listingId: Long): Flow<List<AdoptionApplication>> =
        dao.observeApplications(listingId)

    fun observeMyApplications(): Flow<List<AdoptionApplication>> =
        dao.observeMyApplications(requireLocalUserId())

    suspend fun getListing(id: Long): AdoptionListing =
        dao.getListing(id) ?: throw NoSuchElementException("Adoption listing $id was not found")

    suspend fun isOwnerOfListing(id: Long): Boolean {
        val listing = dao.getListing(id) ?: return false
        return listing.creatorUserId == requireLocalUserId()
    }

    suspend fun createListing(
        listing: AdoptionListing,
        now: Long = System.currentTimeMillis()
    ): Long {
        val creatorUserId = requireLocalUserId()
        val imageUri = copyImage(listing.imageUri)
        return dao.insertListing(
            listing.copy(
                id = 0L,
                creatorUserId = creatorUserId,
                creatorName = displayNameProvider(),
                imageUri = imageUri,
                status = AdoptionListing.STATUS_AVAILABLE,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateListing(
        listing: AdoptionListing,
        now: Long = System.currentTimeMillis()
    ) {
        val existing = getListing(listing.id)
        requireOwner(existing.creatorUserId, "edit this adoption listing")
        dao.updateListing(
            listing.copy(
                creatorUserId = existing.creatorUserId,
                creatorName = existing.creatorName,
                imageUri = copyImage(listing.imageUri),
                status = existing.status,
                createdAt = existing.createdAt,
                updatedAt = now
            )
        )
    }

    suspend fun closeListing(id: Long, now: Long = System.currentTimeMillis()) {
        val listing = getListing(id)
        requireOwner(listing.creatorUserId, "close this adoption listing")
        check(
            listing.status != AdoptionListing.STATUS_ADOPTED &&
                listing.status != AdoptionListing.STATUS_CLOSED
        ) { "Adoption listing $id cannot be closed from status ${listing.status}" }
        dao.updateListing(
            listing.copy(status = AdoptionListing.STATUS_CLOSED, updatedAt = now)
        )
    }

    suspend fun deleteListing(id: Long) {
        val listing = getListing(id)
        requireOwner(listing.creatorUserId, "delete this adoption listing")
        dao.deleteListing(listing)
    }

    suspend fun applyForAdoption(
        listingId: Long,
        contactPhone: String = "",
        contactEmail: String = "",
        message: String = "",
        now: Long = System.currentTimeMillis()
    ): Long {
        val applicantUserId = requireLocalUserId()
        val listing = getListing(listingId)
        check(listing.creatorUserId != applicantUserId) {
            "You cannot apply to your own adoption listing"
        }
        check(
            listing.status != AdoptionListing.STATUS_ADOPTED &&
                listing.status != AdoptionListing.STATUS_CLOSED
        ) { "Adoption listing $listingId is not accepting applications" }

        return dao.insertApplication(
            AdoptionApplication(
                listingId = listingId,
                applicantUserId = applicantUserId,
                applicantName = displayNameProvider(),
                contactPhone = contactPhone.trim(),
                contactEmail = contactEmail.trim(),
                message = message.trim(),
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun acceptApplication(
        listingId: Long,
        applicationId: Long,
        now: Long = System.currentTimeMillis()
    ) {
        val listing = getListing(listingId)
        requireOwner(listing.creatorUserId, "accept an adoption application")
        dao.acceptApplicationTransaction(listingId, applicationId, now)
    }

    suspend fun rejectApplication(
        listingId: Long,
        applicationId: Long,
        now: Long = System.currentTimeMillis()
    ) {
        val listing = getListing(listingId)
        requireOwner(listing.creatorUserId, "reject an adoption application")
        val application = dao.getApplication(applicationId)
            ?: throw NoSuchElementException("Adoption application $applicationId was not found")
        check(application.listingId == listingId) {
            "Adoption application $applicationId does not belong to listing $listingId"
        }
        check(application.status == AdoptionApplication.STATUS_PENDING) {
            "Adoption application $applicationId is not pending"
        }
        dao.updateApplication(
            application.copy(status = AdoptionApplication.STATUS_REJECTED, updatedAt = now)
        )
    }

    suspend fun cancelApplication(
        applicationId: Long,
        now: Long = System.currentTimeMillis()
    ) {
        val application = dao.getApplication(applicationId)
            ?: throw NoSuchElementException("Adoption application $applicationId was not found")
        requireOwner(application.applicantUserId, "cancel this adoption application")
        check(application.status == AdoptionApplication.STATUS_PENDING) {
            "Adoption application $applicationId is not pending"
        }
        dao.updateApplication(
            application.copy(status = AdoptionApplication.STATUS_CANCELLED, updatedAt = now)
        )
    }

    private fun copyImage(imageUri: String?): String? {
        if (imageUri == null) return null
        return imageStore.copyToInternal(imageUri)
            ?: throw IllegalStateException("Could not copy adoption listing image to internal storage")
    }

    private fun requireLocalUserId(): String =
        localUserIdProvider().takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Local user ID is not available")

    private fun requireOwner(ownerUserId: String, action: String) {
        check(ownerUserId == requireLocalUserId()) { "Only the owner can $action" }
    }
}
