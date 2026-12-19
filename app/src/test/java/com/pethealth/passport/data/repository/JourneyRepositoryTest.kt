package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.PetMemory
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyRepositoryTest {

    private val now = 10_000_000L
    private val userId = "user-1"
    private val petDao = FakePetDao()
    private val dao = FakeJourneyDao()
    private val images = FakeImageStorage()
    private val posts = FakeCommunityPostCreator()
    private var clock = now

    private fun repo(
        user: String = userId,
        references: ImageReferenceChecker = FakeImageReferenceChecker()
    ): JourneyRepository = JourneyRepository(
        dao = dao,
        petDao = petDao,
        transactions = FakeTransactionRunner(),
        imageStorage = images,
        imageReferences = references,
        userIdProvider = { user },
        postCreator = posts,
        clock = { clock }
    )

    private fun addPet(name: String = "Milo"): Long =
        petDao.add(Pet(name = name, species = "dog"))

    private fun <T> assertJourneyError(result: Result<T>, error: JourneyError) {
        assertTrue(result.isFailure)
        assertEquals(error, (result.exceptionOrNull() as JourneyException).error)
    }

    @Test
    fun createMemory_linksToPetAndStoresOrderedImages() = runBlocking {
        val petId = addPet()
        val id = repo().createMemory(
            petId = petId,
            title = "  First beach day  ",
            description = "Ran into the water",
            category = PetMemory.CATEGORY_FIRST_EXPERIENCE,
            occurredAt = now - 1_000,
            privacy = PetMemory.PRIVACY_PRIVATE,
            imageUris = listOf("content://a", "content://b")
        ).getOrThrow()

        val memory = dao.getMemory(id)!!
        assertEquals(petId, memory.petId)
        assertEquals(userId, memory.ownerId)
        assertEquals("First beach day", memory.title)
        assertEquals(
            listOf("stored/content://a", "stored/content://b"),
            dao.getImages(id).sortedBy { it.position }.map { it.imageUri }
        )
    }

    @Test
    fun createMemory_validationAndMissingPetFail() = runBlocking {
        val petId = addPet()
        assertJourneyError(
            repo().createMemory(petId, " ", "", PetMemory.CATEGORY_MILESTONE, now, PetMemory.PRIVACY_PRIVATE, emptyList()),
            JourneyError.TITLE_REQUIRED
        )
        assertJourneyError(
            repo().createMemory(petId, "Future", "", PetMemory.CATEGORY_MILESTONE, now + 1, PetMemory.PRIVACY_PRIVATE, emptyList()),
            JourneyError.INVALID_DATE
        )
        assertJourneyError(
            repo().createMemory(999L, "Missing pet", "", PetMemory.CATEGORY_MILESTONE, now, PetMemory.PRIVACY_PRIVATE, emptyList()),
            JourneyError.PET_NOT_FOUND
        )
        assertEquals(0, dao.memoryCount())
    }

    @Test
    fun timeline_sortedNewestFirstAndFilteredByPet() = runBlocking {
        val pet1 = addPet("Milo")
        val pet2 = addPet("Luna")
        val repo = repo()
        repo.createMemory(pet1, "Old", "", PetMemory.CATEGORY_MILESTONE, now - 5_000, PetMemory.PRIVACY_PRIVATE, emptyList())
        repo.createMemory(pet1, "New", "", PetMemory.CATEGORY_BIRTHDAY, now - 1_000, PetMemory.PRIVACY_PRIVATE, emptyList())
        repo.createMemory(pet2, "Other pet", "", PetMemory.CATEGORY_MILESTONE, now - 2_000, PetMemory.PRIVACY_PRIVATE, emptyList())

        val timeline = repo.timeline(pet1).first()
        assertEquals(listOf("New", "Old"), timeline.map { it.memory.title })
    }

    @Test
    fun updateMemory_onlyOwnerAndReplacesImagesCleaningRemovedFiles() = runBlocking {
        val petId = addPet()
        val ownerRepo = repo()
        val id = ownerRepo.createMemory(
            petId, "Trip", "", PetMemory.CATEGORY_GROWTH, now - 100,
            PetMemory.PRIVACY_PRIVATE, listOf("a", "b")
        ).getOrThrow()

        images.deleted.clear()
        val updated = ownerRepo.updateMemory(
            memoryId = id,
            title = "Trip updated",
            description = "more",
            category = PetMemory.CATEGORY_GROWTH,
            occurredAt = now - 50,
            privacy = PetMemory.PRIVACY_SHARED,
            imageUris = listOf("stored/a", "c")
        )
        assertTrue(updated.isSuccess)
        assertEquals("Trip updated", dao.getMemory(id)!!.title)
        assertEquals(
            listOf("stored/a", "stored/c"),
            dao.getImages(id).sortedBy { it.position }.map { it.imageUri }
        )
        assertEquals(listOf("stored/b"), images.deleted)

        assertJourneyError(
            repo("user-2").updateMemory(
                id, "Hack", "", PetMemory.CATEGORY_GROWTH, now - 10,
                PetMemory.PRIVACY_PRIVATE, emptyList()
            ),
            JourneyError.NOT_OWNER
        )
        assertEquals("Trip updated", dao.getMemory(id)!!.title)
    }

    @Test
    fun deleteMemory_onlyOwnerRemovesMemoryAndFiles() = runBlocking {
        val petId = addPet()
        val ownerRepo = repo()
        val id = ownerRepo.createMemory(
            petId, "Delete me", "", PetMemory.CATEGORY_OTHER, now - 10,
            PetMemory.PRIVACY_PRIVATE, listOf("x")
        ).getOrThrow()

        assertJourneyError(
            repo("user-2").deleteMemory(id),
            JourneyError.NOT_OWNER
        )
        assertEquals(1, dao.memoryCount())

        images.deleted.clear()
        assertTrue(ownerRepo.deleteMemory(id).isSuccess)
        assertEquals(0, dao.memoryCount())
        assertEquals(listOf("stored/x"), images.deleted)
    }

    @Test
    fun deleteMemory_keepsImageReferencedElsewhere() = runBlocking {
        val petId = addPet()
        val id = repo().createMemory(
            petId, "Shared photo", "", PetMemory.CATEGORY_OTHER, now - 10,
            PetMemory.PRIVACY_PRIVATE, listOf("shared")
        ).getOrThrow()

        images.deleted.clear()
        val result = repo(
            references = FakeImageReferenceChecker(setOf("stored/shared"))
        ).deleteMemory(id)

        assertTrue(result.isSuccess)
        assertEquals(0, dao.memoryCount())
        assertTrue(images.deleted.isEmpty())
    }

    @Test
    fun shareToCommunity_createsOneSummaryPostAndMarksShared() = runBlocking {
        val petId = addPet("Milo")
        val ownerRepo = repo()
        val id = ownerRepo.createMemory(
            petId, "Birthday", "One year old", PetMemory.CATEGORY_BIRTHDAY,
            now - 10, PetMemory.PRIVACY_PRIVATE, listOf("pic")
        ).getOrThrow()

        val postId = ownerRepo.shareToCommunity(id).getOrThrow()
        assertEquals(100L, postId)
        assertEquals(1, posts.calls.size)
        val call = posts.calls.first()
        assertEquals("Birthday\n\nOne year old", call.content)
        assertEquals("dog", call.speciesTag)
        assertEquals("Milo", call.petName)
        assertEquals("stored/pic", call.imageUri)
        val memory = dao.getMemory(id)!!
        assertEquals(postId, memory.linkedPostId)
        assertEquals(PetMemory.PRIVACY_SHARED, memory.privacy)

        assertJourneyError(ownerRepo.shareToCommunity(id), JourneyError.ALREADY_SHARED)
        assertJourneyError(repo("user-2").shareToCommunity(id), JourneyError.NOT_OWNER)
        assertEquals(1, posts.calls.size)
    }
}
