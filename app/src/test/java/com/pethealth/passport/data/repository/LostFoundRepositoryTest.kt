package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LostFoundRepositoryTest {
    @Test
    fun createsLostAndFoundReportsWithOptionalPetId() = runBlocking {
        val dao = FakeLostFoundDao()
        val repository = LostFoundRepository(dao, unusedImageStore(), { "owner" }, { "Owner" })

        val lostId = repository.createReport(
            newReport(LostFoundReport.KIND_LOST).copy(
                petId = 12L,
                imageUri = "file:///tmp/lost-pet.jpg"
            ),
            now = 100L
        )
        val foundId = repository.createReport(
            newReport(LostFoundReport.KIND_FOUND).copy(petId = null),
            now = 200L
        )

        val lost = repository.getReport(lostId)
        val found = repository.getReport(foundId)
        assertEquals(LostFoundReport.KIND_LOST, lost.kind)
        assertEquals(12L, lost.petId)
        assertEquals("/tmp/lost-pet.jpg", lost.imageUri)
        assertEquals(LostFoundReport.KIND_FOUND, found.kind)
        assertEquals(null, found.petId)
        assertEquals("owner", lost.creatorUserId)
        assertEquals(LostFoundReport.STATUS_ACTIVE, found.status)
        assertEquals(listOf(foundId, lostId), repository.observeReports().first().map { it.id })
        assertEquals(listOf(lostId), repository.observeReports(LostFoundReport.KIND_LOST)
            .first().map { it.id })
    }

    @Test
    fun addsAndObservesSightingForActiveReport() = runBlocking {
        val dao = FakeLostFoundDao()
        val repository = LostFoundRepository(dao, unusedImageStore(), { "reporter-id" }, { "Reporter" })
        val reportId = repository.createReport(newReport(LostFoundReport.KIND_FOUND), now = 1L)

        val sightingId = repository.addSighting(
            LostFoundSighting(
                reportId = reportId,
                reporterUserId = "ignored-id",
                reporterName = "Ignored name",
                location = "Park",
                description = "Seen near the gate",
                imageUri = "file:///tmp/sighting.jpg"
            ),
            now = 50L
        )

        val sighting = repository.observeSightings(reportId).first().single()
        assertEquals(sightingId, sighting.id)
        assertEquals("reporter-id", sighting.reporterUserId)
        assertEquals("Reporter", sighting.reporterName)
        assertEquals(50L, sighting.createdAt)
        assertEquals("/tmp/sighting.jpg", sighting.imageUri)
    }

    @Test
    fun refusesSightingsForClosedOrReunitedReports() = runBlocking {
        val dao = FakeLostFoundDao()
        val repository = LostFoundRepository(dao, unusedImageStore(), { "owner" }, { "Owner" })

        for (status in listOf(LostFoundReport.STATUS_CLOSED, LostFoundReport.STATUS_REUNITED)) {
            val reportId = repository.createReport(newReport(LostFoundReport.KIND_LOST))
            repository.updateReportStatus(reportId, status)
            assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    repository.addSighting(
                        LostFoundSighting(
                            reportId = reportId,
                            reporterUserId = "reporter",
                            reporterName = "Reporter",
                            location = "Street",
                            description = "Seen"
                        )
                    )
                }
            }
        }
    }

    @Test
    fun updatesReunitedAndClosedStatusesAndChecksReportOwnership() = runBlocking {
        val dao = FakeLostFoundDao()
        var currentUserId = "owner"
        val repository = LostFoundRepository(
            dao,
            unusedImageStore(),
            { currentUserId },
            { "Name" }
        )
        val reunitedId = repository.createReport(newReport(LostFoundReport.KIND_LOST), now = 1L)
        val closedId = repository.createReport(newReport(LostFoundReport.KIND_FOUND), now = 2L)

        currentUserId = "other-user"
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                repository.updateReport(repository.getReport(reunitedId).copy(description = "Changed"))
            }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.markReunited(reunitedId) }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.closeReport(closedId) }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking { repository.deleteReport(reunitedId) }
        }

        currentUserId = "owner"
        repository.updateReport(
            repository.getReport(reunitedId).copy(description = "Updated details"),
            now = 10L
        )
        assertEquals("Updated details", repository.getReport(reunitedId).description)
        repository.markReunited(reunitedId, now = 20L)
        repository.closeReport(closedId, now = 30L)
        assertEquals(LostFoundReport.STATUS_REUNITED, repository.getReport(reunitedId).status)
        assertEquals(LostFoundReport.STATUS_CLOSED, repository.getReport(closedId).status)
        assertEquals(20L, repository.getReport(reunitedId).updatedAt)
    }

    private fun newReport(kind: String) = LostFoundReport(
        kind = kind,
        creatorUserId = "ignored",
        petName = "Milo",
        species = "dog",
        location = "Central park",
        description = "Brown dog"
    )
}
