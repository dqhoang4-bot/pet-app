package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LostFoundRepositoryTest {
    private fun repo(
        dao: FakeLostFoundDao,
        images: FakeImageStorage = FakeImageStorage(),
        references: ImageReferenceChecker = FakeImageReferenceChecker(),
        userId: () -> String,
        name: () -> String
    ) = LostFoundRepository(
        dao = dao,
        imageStorage = images,
        imageReferences = references,
        localUserIdProvider = userId,
        displayNameProvider = name
    )

    @Test
    fun createsLostAndFoundReportsWithOptionalPetId() = runBlocking {
        val dao = FakeLostFoundDao()
        val repository = repo(
            dao = dao,
            userId = { "owner" },
            name = { "Owner" }
        )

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
        assertEquals("stored/file:///tmp/lost-pet.jpg", lost.imageUri)
        assertEquals(LostFoundReport.KIND_FOUND, found.kind)
        assertEquals(null, found.petId)
        assertEquals("owner", lost.creatorUserId)
        assertEquals(LostFoundReport.STATUS_ACTIVE, found.status)
        assertEquals(listOf(foundId, lostId), repository.observeReports().first().map { it.id })
        assertEquals(
            listOf(lostId),
            repository.observeReports(LostFoundReport.KIND_LOST).first().map { it.id }
        )
    }

    @Test
    fun addsAndObservesSightingForActiveReport() = runBlocking {
        val dao = FakeLostFoundDao()
        val repository = repo(
            dao = dao,
            userId = { "reporter-id" },
            name = { "Reporter" }
        )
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
        assertEquals("stored/file:///tmp/sighting.jpg", sighting.imageUri)
    }

    @Test
    fun refusesSightingsForClosedOrReunitedReports() = runBlocking {
        val dao = FakeLostFoundDao()
        val repository = repo(
            dao = dao,
            userId = { "owner" },
            name = { "Owner" }
        )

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
    fun updatesReunitedAndClosedStatusesChecksOwnershipAndLocksEditing() = runBlocking {
        val dao = FakeLostFoundDao()
        var currentUserId = "owner"
        val repository = repo(
            dao = dao,
            userId = { currentUserId },
            name = { "Name" }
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

        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                repository.updateReport(
                    repository.getReport(reunitedId).copy(description = "Edit reunited")
                )
            }
        }
        assertThrows(IllegalStateException::class.java) {
            runBlocking {
                repository.updateReport(
                    repository.getReport(closedId).copy(description = "Edit closed")
                )
            }
        }
        Unit
    }

    @Test
    fun updateReport_replacesImageAndCleansOldImageOnlyWhenUnused() = runBlocking {
        val dao = FakeLostFoundDao()
        val images = FakeImageStorage()
        val reportId = repo(
            dao = dao,
            images = images,
            userId = { "owner" },
            name = { "Owner" }
        ).createReport(
            newReport(LostFoundReport.KIND_LOST).copy(imageUri = "file:///tmp/old.jpg"),
            now = 1L
        )

        val oldStored = "stored/file:///tmp/old.jpg"
        val sharedRepository = repo(
            dao = dao,
            images = images,
            references = FakeImageReferenceChecker(setOf(oldStored)),
            userId = { "owner" },
            name = { "Owner" }
        )
        sharedRepository.updateReport(
            sharedRepository.getReport(reportId).copy(imageUri = "file:///tmp/new.jpg"),
            now = 2L
        )
        assertTrue(images.deleted.isEmpty())

        val normalRepository = repo(
            dao = dao,
            images = images,
            userId = { "owner" },
            name = { "Owner" }
        )
        normalRepository.updateReport(
            normalRepository.getReport(reportId).copy(imageUri = "file:///tmp/new2.jpg"),
            now = 3L
        )
        assertEquals(
            "stored/file:///tmp/new2.jpg",
            normalRepository.getReport(reportId).imageUri
        )
        assertEquals(listOf("stored/file:///tmp/new.jpg"), images.deleted)
    }

    @Test
    fun deleteReport_cleansReportAndSightingImagesOnlyWhenUnused() = runBlocking {
        val dao = FakeLostFoundDao()
        val images = FakeImageStorage()
        val repository = repo(
            dao = dao,
            images = images,
            userId = { "owner" },
            name = { "Owner" }
        )
        val reportId = repository.createReport(
            newReport(LostFoundReport.KIND_LOST).copy(imageUri = "file:///tmp/report.jpg"),
            now = 1L
        )
        repository.addSighting(
            LostFoundSighting(
                reportId = reportId,
                reporterUserId = "reporter",
                reporterName = "Reporter",
                location = "Park",
                description = "With photo",
                imageUri = "file:///tmp/sighting.jpg"
            ),
            now = 2L
        )
        repository.addSighting(
            LostFoundSighting(
                reportId = reportId,
                reporterUserId = "reporter",
                reporterName = "Reporter",
                location = "Park",
                description = "No photo"
            ),
            now = 3L
        )

        images.deleted.clear()
        repository.deleteReport(reportId)
        assertEquals(
            setOf("stored/file:///tmp/report.jpg", "stored/file:///tmp/sighting.jpg"),
            images.deleted.toSet()
        )
    }

    @Test
    fun deleteReport_keepsImagesStillReferencedElsewhere() = runBlocking {
        val dao = FakeLostFoundDao()
        val images = FakeImageStorage()
        val sharedImage = "stored/file:///tmp/shared.jpg"
        val repository = repo(
            dao = dao,
            images = images,
            references = FakeImageReferenceChecker(setOf(sharedImage)),
            userId = { "owner" },
            name = { "Owner" }
        )
        val reportId = repository.createReport(
            newReport(LostFoundReport.KIND_FOUND).copy(imageUri = "file:///tmp/shared.jpg"),
            now = 1L
        )
        repository.addSighting(
            LostFoundSighting(
                reportId = reportId,
                reporterUserId = "reporter",
                reporterName = "Reporter",
                location = "Park",
                description = "Same shared photo",
                imageUri = "file:///tmp/shared.jpg"
            ),
            now = 2L
        )

        images.deleted.clear()
        repository.deleteReport(reportId)
        assertTrue(images.deleted.isEmpty())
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
