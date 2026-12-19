package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.AdoptionDao
import com.pethealth.passport.data.local.dao.LostFoundDao
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

internal class FakeAdoptionDao : AdoptionDao() {
    private val listings = MutableStateFlow<List<AdoptionListing>>(emptyList())
    private val applications = MutableStateFlow<List<AdoptionApplication>>(emptyList())
    private var nextListingId = 1L
    private var nextApplicationId = 1L

    override fun observeListings(): Flow<List<AdoptionListing>> =
        listings.map { items -> items.sortedByDescending(AdoptionListing::createdAt) }

    override fun observeListing(id: Long): Flow<AdoptionListing?> =
        listings.map { items -> items.firstOrNull { it.id == id } }

    override suspend fun getListing(id: Long): AdoptionListing? =
        listings.value.firstOrNull { it.id == id }

    override suspend fun getAllListings(): List<AdoptionListing> = listings.value

    override suspend fun getAllApplications(): List<AdoptionApplication> = applications.value

    override suspend fun insertListing(listing: AdoptionListing): Long {
        val id = nextListingId++
        listings.value = listings.value + listing.copy(id = id)
        return id
    }

    override suspend fun updateListing(listing: AdoptionListing) {
        listings.value = listings.value.map { if (it.id == listing.id) listing else it }
    }

    override suspend fun deleteListing(listing: AdoptionListing) {
        listings.value = listings.value.filterNot { it.id == listing.id }
        applications.value = applications.value.filterNot { it.listingId == listing.id }
    }

    override fun observeApplications(listingId: Long): Flow<List<AdoptionApplication>> =
        applications.map { items ->
            items.filter { it.listingId == listingId }.sortedByDescending(AdoptionApplication::createdAt)
        }

    override fun observeMyApplications(applicantUserId: String): Flow<List<AdoptionApplication>> =
        applications.map { items ->
            items.filter { it.applicantUserId == applicantUserId }
                .sortedByDescending(AdoptionApplication::createdAt)
        }

    override suspend fun getApplication(id: Long): AdoptionApplication? =
        applications.value.firstOrNull { it.id == id }

    override suspend fun getApplicationByApplicant(
        listingId: Long,
        applicantUserId: String
    ): AdoptionApplication? =
        applications.value.firstOrNull {
            it.listingId == listingId && it.applicantUserId == applicantUserId
        }

    override suspend fun insertApplication(application: AdoptionApplication): Long {
        val id = nextApplicationId++
        applications.value = applications.value + application.copy(id = id)
        return id
    }

    override suspend fun updateApplication(application: AdoptionApplication) {
        applications.value = applications.value.map {
            if (it.id == application.id) application else it
        }
    }

    override suspend fun deleteApplication(application: AdoptionApplication) {
        applications.value = applications.value.filterNot { it.id == application.id }
    }

    override suspend fun deleteAllApplications() {
        applications.value = emptyList()
    }

    override suspend fun deleteDemoListings() {
        listings.value = listings.value.filterNot { it.creatorUserId.startsWith("seed-") }
    }

    override suspend fun deleteAllListings() {
        listings.value = emptyList()
    }

    override suspend fun acceptPendingApplication(
        listingId: Long,
        applicationId: Long,
        now: Long
    ): Int {
        val application = applications.value.firstOrNull {
            it.id == applicationId &&
                it.listingId == listingId &&
                it.status == AdoptionApplication.STATUS_PENDING
        } ?: return 0
        applications.value = applications.value.map {
            if (it.id == application.id) {
                it.copy(status = AdoptionApplication.STATUS_ACCEPTED, updatedAt = now)
            } else {
                it
            }
        }
        return 1
    }

    override suspend fun markListingAdopted(listingId: Long, now: Long): Int {
        val listing = listings.value.firstOrNull {
            it.id == listingId && it.status == AdoptionListing.STATUS_AVAILABLE
        } ?: return 0
        listings.value = listings.value.map {
            if (it.id == listing.id) {
                it.copy(status = AdoptionListing.STATUS_ADOPTED, updatedAt = now)
            } else {
                it
            }
        }
        return 1
    }

    override suspend fun rejectOtherPendingApplications(
        listingId: Long,
        applicationId: Long,
        now: Long
    ) {
        applications.value = applications.value.map {
            if (
                it.listingId == listingId &&
                it.id != applicationId &&
                it.status == AdoptionApplication.STATUS_PENDING
            ) {
                it.copy(status = AdoptionApplication.STATUS_REJECTED, updatedAt = now)
            } else {
                it
            }
        }
    }
}

internal class FakeLostFoundDao : LostFoundDao {
    private val reports = MutableStateFlow<List<LostFoundReport>>(emptyList())
    private val sightings = MutableStateFlow<List<LostFoundSighting>>(emptyList())
    private var nextReportId = 1L
    private var nextSightingId = 1L

    override fun observeReports(kind: String?): Flow<List<LostFoundReport>> =
        reports.map { items ->
            (if (kind == null) items else items.filter { it.kind == kind })
                .sortedByDescending(LostFoundReport::createdAt)
        }

    override fun observeReport(id: Long): Flow<LostFoundReport?> =
        reports.map { items -> items.firstOrNull { it.id == id } }

    override suspend fun getReport(id: Long): LostFoundReport? =
        reports.value.firstOrNull { it.id == id }

    override suspend fun getAllReports(): List<LostFoundReport> = reports.value

    override suspend fun getAllSightings(): List<LostFoundSighting> = sightings.value

    override suspend fun insertReport(report: LostFoundReport): Long {
        val id = nextReportId++
        reports.value = reports.value + report.copy(id = id)
        return id
    }

    override suspend fun updateReport(report: LostFoundReport) {
        reports.value = reports.value.map { if (it.id == report.id) report else it }
    }

    override suspend fun deleteReport(report: LostFoundReport) {
        reports.value = reports.value.filterNot { it.id == report.id }
        sightings.value = sightings.value.filterNot { it.reportId == report.id }
    }

    override suspend fun updateReportStatus(reportId: Long, status: String, now: Long): Int {
        val report = reports.value.firstOrNull { it.id == reportId } ?: return 0
        reports.value = reports.value.map {
            if (it.id == report.id) it.copy(status = status, updatedAt = now) else it
        }
        return 1
    }

    override fun observeSightings(reportId: Long): Flow<List<LostFoundSighting>> =
        sightings.map { items ->
            items.filter { it.reportId == reportId }.sortedByDescending(LostFoundSighting::createdAt)
        }

    override suspend fun getSightings(reportId: Long): List<LostFoundSighting> =
        sightings.value
            .filter { it.reportId == reportId }
            .sortedByDescending(LostFoundSighting::createdAt)

    override suspend fun getSighting(id: Long): LostFoundSighting? =
        sightings.value.firstOrNull { it.id == id }

    override suspend fun insertSighting(sighting: LostFoundSighting): Long {
        val id = nextSightingId++
        sightings.value = sightings.value + sighting.copy(id = id)
        return id
    }

    override suspend fun updateSighting(sighting: LostFoundSighting) {
        sightings.value = sightings.value.map { if (it.id == sighting.id) sighting else it }
    }

    override suspend fun deleteSighting(sighting: LostFoundSighting) {
        sightings.value = sightings.value.filterNot { it.id == sighting.id }
    }

    override suspend fun deleteAllSightings() {
        sightings.value = emptyList()
    }

    override suspend fun deleteDemoReports() {
        reports.value = reports.value.filterNot { it.creatorUserId.startsWith("seed-") }
    }

    override suspend fun deleteAllReports() {
        reports.value = emptyList()
    }
}
