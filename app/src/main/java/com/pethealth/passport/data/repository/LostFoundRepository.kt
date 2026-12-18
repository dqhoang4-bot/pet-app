package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.LostFoundDao
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.util.ImageStore
import kotlinx.coroutines.flow.Flow

class LostFoundRepository(
    private val dao: LostFoundDao,
    private val imageStore: ImageStore,
    private val localUserIdProvider: () -> String,
    private val displayNameProvider: () -> String
) {
    fun observeReports(kind: String? = null): Flow<List<LostFoundReport>> =
        dao.observeReports(kind)

    fun observeReport(id: Long): Flow<LostFoundReport?> = dao.observeReport(id)

    fun observeSightings(reportId: Long): Flow<List<LostFoundSighting>> =
        dao.observeSightings(reportId)

    suspend fun getReport(id: Long): LostFoundReport =
        dao.getReport(id) ?: throw NoSuchElementException("Lost/found report $id was not found")

    suspend fun isOwnerOfReport(id: Long): Boolean {
        val report = dao.getReport(id) ?: return false
        return report.creatorUserId == requireLocalUserId()
    }

    suspend fun createReport(
        report: LostFoundReport,
        now: Long = System.currentTimeMillis()
    ): Long {
        val imageUri = copyImage(report.imageUri)
        return dao.insertReport(
            report.copy(
                id = 0L,
                creatorUserId = requireLocalUserId(),
                imageUri = imageUri,
                status = LostFoundReport.STATUS_ACTIVE,
                createdAt = now,
                updatedAt = now
            )
        )
    }

    suspend fun updateReport(
        report: LostFoundReport,
        now: Long = System.currentTimeMillis()
    ) {
        val existing = getReport(report.id)
        requireOwner(existing.creatorUserId, "edit this lost/found report")
        dao.updateReport(
            report.copy(
                creatorUserId = existing.creatorUserId,
                imageUri = copyImage(report.imageUri),
                status = existing.status,
                createdAt = existing.createdAt,
                updatedAt = now
            )
        )
    }

    suspend fun updateReportStatus(
        reportId: Long,
        status: String,
        now: Long = System.currentTimeMillis()
    ) {
        require(status == LostFoundReport.STATUS_REUNITED || status == LostFoundReport.STATUS_CLOSED) {
            "Only reunited or closed are supported status updates"
        }
        val report = getReport(reportId)
        requireOwner(report.creatorUserId, "update this lost/found report status")
        check(report.status == LostFoundReport.STATUS_ACTIVE) {
            "Lost/found report $reportId is not active"
        }
        check(dao.updateReportStatus(reportId, status, now) == 1) {
            "Lost/found report $reportId could not be updated"
        }
    }

    suspend fun markReunited(reportId: Long, now: Long = System.currentTimeMillis()) {
        updateReportStatus(reportId, LostFoundReport.STATUS_REUNITED, now)
    }

    suspend fun closeReport(reportId: Long, now: Long = System.currentTimeMillis()) {
        updateReportStatus(reportId, LostFoundReport.STATUS_CLOSED, now)
    }

    suspend fun deleteReport(reportId: Long) {
        val report = getReport(reportId)
        requireOwner(report.creatorUserId, "delete this lost/found report")
        dao.deleteReport(report)
    }

    suspend fun addSighting(
        sighting: LostFoundSighting,
        now: Long = System.currentTimeMillis()
    ): Long {
        val report = getReport(sighting.reportId)
        check(report.status == LostFoundReport.STATUS_ACTIVE) {
            "Cannot add a sighting to ${report.status} lost/found report ${report.id}"
        }
        return dao.insertSighting(
            sighting.copy(
                id = 0L,
                reporterUserId = requireLocalUserId(),
                reporterName = displayNameProvider(),
                imageUri = copyImage(sighting.imageUri),
                createdAt = now
            )
        )
    }

    private fun copyImage(imageUri: String?): String? {
        if (imageUri == null) return null
        return imageStore.copyToInternal(imageUri)
            ?: throw IllegalStateException("Could not copy lost/found image to internal storage")
    }

    private fun requireLocalUserId(): String =
        localUserIdProvider().takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Local user ID is not available")

    private fun requireOwner(ownerUserId: String, action: String) {
        check(ownerUserId == requireLocalUserId()) { "Only the owner can $action" }
    }
}
