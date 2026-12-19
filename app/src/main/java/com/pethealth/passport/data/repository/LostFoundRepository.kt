package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.DirectTransactionRunner
import com.pethealth.passport.data.local.TransactionRunner
import com.pethealth.passport.data.local.dao.LostFoundDao
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.util.ImageStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class LostFoundRepository(
    private val dao: LostFoundDao,
    private val imageStorage: ImageStorage,
    private val imageReferences: ImageReferenceChecker,
    private val localUserIdProvider: () -> String,
    private val displayNameProvider: () -> String,
    private val transactions: TransactionRunner = DirectTransactionRunner,
    private val feedIndex: FeedIndexWriter = NoOpFeedIndexWriter
) {
    fun observeReports(kind: String? = null): Flow<List<LostFoundReport>> =
        dao.observeReports(kind)

    fun observeMyReports(): Flow<List<LostFoundReport>> = dao.observeReports().map { items ->
        val userId = requireLocalUserId()
        items.filter { it.creatorUserId == userId }
    }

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
        return try {
            transactions.runInTransaction {
                val id = dao.insertReport(
                    report.copy(
                        id = 0L,
                        creatorUserId = requireLocalUserId(),
                        imageUri = imageUri,
                        status = LostFoundReport.STATUS_ACTIVE,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                feedIndex.index(feedType(report.kind), id, now)
                id
            }
        } catch (t: Throwable) {
            cleanupImageIfUnused(imageStorage, imageReferences, imageUri)
            throw t
        }
    }

    suspend fun updateReport(
        report: LostFoundReport,
        now: Long = System.currentTimeMillis()
    ) {
        val existing = getReport(report.id)
        requireOwner(existing.creatorUserId, "edit this lost/found report")
        check(existing.status == LostFoundReport.STATUS_ACTIVE) {
            "Lost/found report ${report.id} cannot be edited from status ${existing.status}"
        }
        val newImageUri = copyImage(report.imageUri)
        try {
            transactions.runInTransaction {
                dao.updateReport(
                    report.copy(
                        creatorUserId = existing.creatorUserId,
                        imageUri = newImageUri,
                        status = existing.status,
                        createdAt = existing.createdAt,
                        updatedAt = now
                    )
                )
                feedIndex.remove(FeedItem.TYPE_LOST, report.id)
                feedIndex.remove(FeedItem.TYPE_FOUND, report.id)
                if (report.status == LostFoundReport.STATUS_ACTIVE) {
                    feedIndex.index(feedType(report.kind), report.id, existing.createdAt)
                }
            }
        } catch (t: Throwable) {
            cleanupImageIfUnused(imageStorage, imageReferences, newImageUri)
            throw t
        }
        cleanupImageIfUnused(imageStorage, imageReferences, existing.imageUri)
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
        transactions.runInTransaction {
            check(dao.updateReportStatus(reportId, status, now) == 1) {
                "Lost/found report $reportId could not be updated"
            }
            feedIndex.remove(FeedItem.TYPE_LOST, reportId)
            feedIndex.remove(FeedItem.TYPE_FOUND, reportId)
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
        val sightings = dao.getSightings(reportId)
        val imageUris = (listOf(report.imageUri) + sightings.map { it.imageUri })
            .filterNotNull()
            .filter { it.isNotBlank() }
            .distinctBy { it.removePrefix("file://") }
        transactions.runInTransaction {
            dao.deleteReport(report)
            feedIndex.remove(FeedItem.TYPE_LOST, reportId)
            feedIndex.remove(FeedItem.TYPE_FOUND, reportId)
        }
        imageUris.forEach { cleanupImageIfUnused(imageStorage, imageReferences, it) }
    }

    suspend fun addSighting(
        sighting: LostFoundSighting,
        now: Long = System.currentTimeMillis()
    ): Long {
        val report = getReport(sighting.reportId)
        check(report.status == LostFoundReport.STATUS_ACTIVE) {
            "Cannot add a sighting to ${report.status} lost/found report ${report.id}"
        }
        val imageUri = copyImage(sighting.imageUri)
        return try {
            dao.insertSighting(
                sighting.copy(
                    id = 0L,
                    reporterUserId = requireLocalUserId(),
                    reporterName = displayNameProvider(),
                    imageUri = imageUri,
                    createdAt = now
                )
            )
        } catch (t: Throwable) {
            cleanupImageIfUnused(imageStorage, imageReferences, imageUri)
            throw t
        }
    }

    private fun copyImage(imageUri: String?): String? {
        if (imageUri == null) return null
        return imageStorage.copyToInternal(imageUri)
            ?: throw IllegalStateException("Could not copy lost/found image to internal storage")
    }

    private fun requireLocalUserId(): String =
        localUserIdProvider().takeIf(String::isNotBlank)
            ?: throw IllegalStateException("Local user ID is not available")

    private fun requireOwner(ownerUserId: String, action: String) {
        check(ownerUserId == requireLocalUserId()) { "Only the owner can $action" }
    }

    private fun feedType(kind: String): String =
        if (kind == LostFoundReport.KIND_FOUND) FeedItem.TYPE_FOUND else FeedItem.TYPE_LOST
}
