package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import kotlinx.coroutines.flow.Flow

@Dao
abstract class AdoptionDao {
    @Query("SELECT * FROM adoption_listings ORDER BY createdAt DESC")
    abstract fun observeListings(): Flow<List<AdoptionListing>>

    @Query("SELECT * FROM adoption_listings WHERE id = :id")
    abstract fun observeListing(id: Long): Flow<AdoptionListing?>

    @Query("SELECT * FROM adoption_listings WHERE id = :id")
    abstract suspend fun getListing(id: Long): AdoptionListing?

    @Query("SELECT * FROM adoption_listings ORDER BY id ASC")
    abstract suspend fun getAllListings(): List<AdoptionListing>

    @Query("SELECT * FROM adoption_applications ORDER BY id ASC")
    abstract suspend fun getAllApplications(): List<AdoptionApplication>

    @Insert
    abstract suspend fun insertListing(listing: AdoptionListing): Long

    @Update
    abstract suspend fun updateListing(listing: AdoptionListing)

    @Delete
    abstract suspend fun deleteListing(listing: AdoptionListing)

    @Query(
        "SELECT * FROM adoption_applications " +
            "WHERE listingId = :listingId ORDER BY createdAt DESC"
    )
    abstract fun observeApplications(listingId: Long): Flow<List<AdoptionApplication>>

    @Query(
        "SELECT * FROM adoption_applications " +
            "WHERE applicantUserId = :applicantUserId ORDER BY createdAt DESC"
    )
    abstract fun observeMyApplications(applicantUserId: String): Flow<List<AdoptionApplication>>

    @Query("SELECT * FROM adoption_applications WHERE id = :id")
    abstract suspend fun getApplication(id: Long): AdoptionApplication?

    @Query(
        "SELECT * FROM adoption_applications " +
            "WHERE listingId = :listingId AND applicantUserId = :applicantUserId LIMIT 1"
    )
    abstract suspend fun getApplicationByApplicant(
        listingId: Long,
        applicantUserId: String
    ): AdoptionApplication?

    @Insert
    abstract suspend fun insertApplication(application: AdoptionApplication): Long

    @Update
    abstract suspend fun updateApplication(application: AdoptionApplication)

    @Delete
    abstract suspend fun deleteApplication(application: AdoptionApplication)

    @Query("DELETE FROM adoption_applications")
    abstract suspend fun deleteAllApplications()

    @Query("DELETE FROM adoption_listings WHERE creatorUserId LIKE 'seed-%'")
    abstract suspend fun deleteDemoListings()

    @Query("DELETE FROM adoption_listings")
    abstract suspend fun deleteAllListings()

    @Transaction
    open suspend fun acceptApplicationTransaction(
        listingId: Long,
        applicationId: Long,
        now: Long
    ) {
        check(acceptPendingApplication(listingId, applicationId, now) == 1) {
            "Pending application $applicationId was not found for listing $listingId"
        }
        check(markListingAdopted(listingId, now) == 1) {
            "Available listing $listingId was not found"
        }
        rejectOtherPendingApplications(listingId, applicationId, now)
    }

    @Query(
        "UPDATE adoption_applications SET status = 'accepted', updatedAt = :now " +
            "WHERE id = :applicationId AND listingId = :listingId AND status = 'pending'"
    )
    protected abstract suspend fun acceptPendingApplication(
        listingId: Long,
        applicationId: Long,
        now: Long
    ): Int

    @Query(
        "UPDATE adoption_listings SET status = 'adopted', updatedAt = :now " +
            "WHERE id = :listingId AND status = 'available'"
    )
    protected abstract suspend fun markListingAdopted(listingId: Long, now: Long): Int

    @Query(
        "UPDATE adoption_applications SET status = 'rejected', updatedAt = :now " +
            "WHERE listingId = :listingId AND id != :applicationId AND status = 'pending'"
    )
    protected abstract suspend fun rejectOtherPendingApplications(
        listingId: Long,
        applicationId: Long,
        now: Long
    )
}
