package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.TransactionRunner
import com.pethealth.passport.data.local.dao.JourneyDao
import com.pethealth.passport.data.local.dao.PetDao
import com.pethealth.passport.data.local.entity.MemoryImage
import com.pethealth.passport.data.local.entity.PetMemory
import com.pethealth.passport.data.local.model.PetMemoryWithImages
import com.pethealth.passport.util.ImageStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class JourneyRepository(
    private val dao: JourneyDao,
    private val petDao: PetDao,
    private val transactions: TransactionRunner,
    private val imageStorage: ImageStorage,
    private val imageReferences: ImageReferenceChecker,
    private val userIdProvider: () -> String,
    private val postCreator: CommunityPostCreator,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val showLocalPersonalData: () -> Boolean = { true }
) {
    val currentUserId: String
        get() = userIdProvider()

    fun timeline(petId: Long): Flow<List<PetMemoryWithImages>> =
        dao.observeTimeline(petId).map { entries ->
            if (!showLocalPersonalData()) return@map emptyList()
            entries
                .map { entry ->
                    entry.copy(images = entry.images.sortedWith(IMAGE_ORDER))
                }
                .sortedWith(MEMORY_ORDER)
        }

    fun memory(id: Long): Flow<PetMemoryWithImages?> =
        dao.observeMemory(id).map { entry ->
            if (!showLocalPersonalData()) return@map null
            entry?.copy(images = entry.images.sortedWith(IMAGE_ORDER))
        }

    suspend fun getMemory(id: Long): PetMemory? =
        if (showLocalPersonalData()) dao.getMemory(id) else null

    suspend fun createMemory(
        petId: Long,
        title: String,
        description: String,
        category: String,
        occurredAt: Long,
        privacy: String,
        imageUris: List<String>
    ): Result<Long> = runCatching {
        val cleanTitle = title.trim()
        val now = clock()
        validateFields(cleanTitle, category, privacy, occurredAt, now)
        if (petDao.getById(petId) == null) throw JourneyException(JourneyError.PET_NOT_FOUND)
        val ownerId = userIdProvider()
        val stored = storeImages(imageUris)
        try {
            transactions.runInTransaction {
                val memoryId = dao.insertMemory(
                    PetMemory(
                        petId = petId,
                        ownerId = ownerId,
                        title = cleanTitle,
                        description = description.trim(),
                        category = category,
                        occurredAt = occurredAt,
                        privacy = privacy,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (stored.isNotEmpty()) {
                    dao.insertImages(
                        stored.mapIndexed { index, uri ->
                            MemoryImage(
                                memoryId = memoryId,
                                imageUri = uri,
                                position = index
                            )
                        }
                    )
                }
                memoryId
            }
        } catch (t: Throwable) {
            deleteNewImages(stored, emptyList())
            throw t
        }
    }

    suspend fun updateMemory(
        memoryId: Long,
        title: String,
        description: String,
        category: String,
        occurredAt: Long,
        privacy: String,
        imageUris: List<String>
    ): Result<Unit> = runCatching {
        val existing = dao.getMemory(memoryId) ?: throw JourneyException(JourneyError.MEMORY_NOT_FOUND)
        if (existing.ownerId != userIdProvider()) throw JourneyException(JourneyError.NOT_OWNER)
        val cleanTitle = title.trim()
        val now = clock()
        validateFields(cleanTitle, category, privacy, occurredAt, now)
        val oldImages = dao.getImages(memoryId)
        val stored = storeImages(imageUris)
        try {
            transactions.runInTransaction {
                dao.updateMemory(
                    existing.copy(
                        title = cleanTitle,
                        description = description.trim(),
                        category = category,
                        occurredAt = occurredAt,
                        privacy = privacy,
                        updatedAt = now
                    )
                )
                dao.deleteImages(memoryId)
                if (stored.isNotEmpty()) {
                    dao.insertImages(
                        stored.mapIndexed { index, uri ->
                            MemoryImage(
                                memoryId = memoryId,
                                imageUri = uri,
                                position = index
                            )
                        }
                    )
                }
            }
        } catch (t: Throwable) {
            deleteNewImages(stored, oldImages.map { it.imageUri })
            throw t
        }
        deleteRemovedImages(oldImages.map { it.imageUri }, stored)
    }

    suspend fun deleteMemory(memoryId: Long): Result<Unit> = runCatching {
        val existing = dao.getMemory(memoryId) ?: throw JourneyException(JourneyError.MEMORY_NOT_FOUND)
        if (existing.ownerId != userIdProvider()) throw JourneyException(JourneyError.NOT_OWNER)
        val oldImages = dao.getImages(memoryId)
        transactions.runInTransaction {
            dao.deleteMemoryById(memoryId)
        }
        oldImages.forEach { cleanupImageIfUnused(imageStorage, imageReferences, it.imageUri) }
    }

    suspend fun shareToCommunity(memoryId: Long): Result<Long> = runCatching {
        val existing = dao.getMemory(memoryId) ?: throw JourneyException(JourneyError.MEMORY_NOT_FOUND)
        if (existing.ownerId != userIdProvider()) throw JourneyException(JourneyError.NOT_OWNER)
        if (existing.linkedPostId != null) throw JourneyException(JourneyError.ALREADY_SHARED)
        val pet = petDao.getById(existing.petId)
            ?: throw JourneyException(JourneyError.PET_NOT_FOUND)
        val images = dao.getImages(memoryId).sortedWith(IMAGE_ORDER)
        val content = buildString {
            append(existing.title)
            if (existing.description.isNotBlank()) {
                append("\n\n")
                append(existing.description)
            }
        }
        val postId = postCreator.createPost(
            content = content,
            speciesTag = pet.species,
            petName = pet.name,
            imageUri = images.firstOrNull()?.imageUri
        )
        dao.markShared(memoryId, postId, PetMemory.PRIVACY_SHARED, clock())
        postId
    }

    private fun validateFields(
        title: String,
        category: String,
        privacy: String,
        occurredAt: Long,
        now: Long
    ) {
        if (title.isEmpty()) throw JourneyException(JourneyError.TITLE_REQUIRED)
        if (occurredAt <= 0L || occurredAt > now) {
            throw JourneyException(JourneyError.INVALID_DATE)
        }
        if (category !in PetMemory.CATEGORIES) {
            throw JourneyException(JourneyError.INVALID_CATEGORY)
        }
        if (privacy !in PetMemory.PRIVACIES) {
            throw JourneyException(JourneyError.INVALID_PRIVACY)
        }
    }

    private fun storeImages(uris: List<String>): List<String> =
        uris.filter { it.isNotBlank() }.map { uri ->
            imageStorage.copyToInternal(uri)
                ?: throw JourneyException(JourneyError.IMAGE_COPY_FAILED)
        }

    private suspend fun deleteNewImages(stored: List<String>, oldUris: Collection<String>) {
        val old = oldUris.map(::normalize).toSet()
        stored.filterNot { normalize(it) in old }.forEach {
            cleanupImageIfUnused(imageStorage, imageReferences, it)
        }
    }

    private suspend fun deleteRemovedImages(oldUris: Collection<String>, newUris: Collection<String>) {
        val new = newUris.map(::normalize).toSet()
        oldUris.filterNot { normalize(it) in new }.forEach {
            cleanupImageIfUnused(imageStorage, imageReferences, it)
        }
    }

    private fun normalize(uri: String): String = uri.removePrefix("file://")

    companion object {
        private val IMAGE_ORDER = compareBy<MemoryImage>({ it.position }, { it.id })
        private val MEMORY_ORDER = compareByDescending<PetMemoryWithImages> { it.memory.occurredAt }
            .thenByDescending { it.memory.createdAt }
            .thenByDescending { it.memory.id }
    }
}
