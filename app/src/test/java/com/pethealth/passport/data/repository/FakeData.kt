package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.TransactionRunner
import com.pethealth.passport.data.local.dao.JourneyDao
import com.pethealth.passport.data.local.dao.MeetupDao
import com.pethealth.passport.data.local.dao.PetDao
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupImage
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.entity.MemoryImage
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.PetMemory
import com.pethealth.passport.data.local.model.MeetupRequestWithPet
import com.pethealth.passport.data.local.model.PetMemoryWithImages
import com.pethealth.passport.data.local.model.MeetupSummary
import com.pethealth.passport.util.ImageStorage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class FakeTransactionRunner : TransactionRunner {
    override suspend fun <R> runInTransaction(block: suspend () -> R): R = block()
}

class FakePetDao : PetDao {
    private val pets = linkedMapOf<Long, Pet>()
    private var nextId = 1L

    fun add(pet: Pet): Long {
        val id = if (pet.id != 0L) pet.id else nextId++
        pets[id] = pet.copy(id = id)
        return id
    }

    override fun observeAll(): Flow<List<Pet>> = flowOf(pets.values.sortedBy { it.createdAt })
    override suspend fun getAll(): List<Pet> = pets.values.toList()
    override fun observeById(id: Long): Flow<Pet?> = flowOf(pets[id])
    override suspend fun getById(id: Long): Pet? = pets[id]
    override suspend fun count(): Int = pets.size
    override suspend fun insert(pet: Pet): Long = add(pet)
    override suspend fun update(pet: Pet) {
        pets[pet.id] = pet
    }

    override suspend fun delete(pet: Pet) {
        pets.remove(pet.id)
    }

    override suspend fun deleteAll() {
        pets.clear()
    }
}

class FakeJourneyDao : JourneyDao {
    private val memories = linkedMapOf<Long, PetMemory>()
    private val images = mutableListOf<MemoryImage>()
    private var nextMemoryId = 1L
    private var nextImageId = 1L

    override fun observeTimeline(petId: Long): Flow<List<PetMemoryWithImages>> =
        flowOf(snapshot(petId))

    override fun observeMemory(id: Long): Flow<PetMemoryWithImages?> =
        flowOf(memories[id]?.let { snapshotFor(it) })

    override suspend fun getMemory(id: Long): PetMemory? = memories[id]

    override suspend fun getImages(memoryId: Long): List<MemoryImage> =
        images.filter { it.memoryId == memoryId }

    override suspend fun insertMemory(memory: PetMemory): Long {
        val id = if (memory.id != 0L) memory.id else nextMemoryId++
        memories[id] = memory.copy(id = id)
        return id
    }

    override suspend fun updateMemory(memory: PetMemory) {
        memories[memory.id] = memory
    }

    override suspend fun deleteMemoryById(id: Long) {
        memories.remove(id)
        images.removeAll { it.memoryId == id }
    }

    override suspend fun insertImages(images: List<MemoryImage>) {
        images.forEach { image ->
            val id = if (image.id != 0L) image.id else nextImageId++
            this.images.add(image.copy(id = id))
        }
    }

    override suspend fun deleteImages(memoryId: Long) {
        images.removeAll { it.memoryId == memoryId }
    }

    override suspend fun markShared(id: Long, postId: Long, privacy: String, updatedAt: Long) {
        val memory = memories[id] ?: return
        memories[id] = memory.copy(
            linkedPostId = postId,
            privacy = privacy,
            updatedAt = updatedAt
        )
    }

    override suspend fun deleteAllMemories() {
        memories.clear()
    }

    override suspend fun deleteAllImages() {
        images.clear()
    }

    fun memoryCount(): Int = memories.size

    private fun snapshot(petId: Long): List<PetMemoryWithImages> =
        memories.values
            .filter { it.petId == petId }
            .sortedWith(
                compareByDescending<PetMemory> { it.occurredAt }
                    .thenByDescending { it.createdAt }
                    .thenByDescending { it.id }
            )
            .map { snapshotFor(it) }

    private fun snapshotFor(memory: PetMemory): PetMemoryWithImages =
        PetMemoryWithImages(
            memory = memory,
            images = images.filter { it.memoryId == memory.id }
        )
}

class FakeMeetupDao : MeetupDao {
    private val meetups = linkedMapOf<Long, Meetup>()
    private val requests = linkedMapOf<Long, MeetupRequest>()
    private val interests = linkedMapOf<Long, MeetupInterest>()
    private val images = mutableListOf<MeetupImage>()
    private var nextMeetupId = 1L
    private var nextRequestId = 1L
    private var nextInterestId = 1L
    private var nextImageId = 1L

    override fun observeMeetups(): Flow<List<Meetup>> =
        flowOf(meetups.values.sortedWith(compareBy<Meetup> { it.startAt }.thenBy { it.id }))

    override fun observeMeetupSummaries(): Flow<List<MeetupSummary>> =
        flowOf(
            meetups.values.map { meetup ->
                MeetupSummary(
                    meetup = meetup,
                    hostPetName = "",
                    hostSpecies = "other",
                    acceptedCount = 0,
                    attendingCount = interests.values.count {
                        it.meetupId == meetup.id && it.status == MeetupInterest.STATUS_ATTENDING
                    },
                    interestedCount = interests.values.count {
                        it.meetupId == meetup.id && it.status == MeetupInterest.STATUS_INTERESTED
                    }
                )
            }
        )

    override fun observeMeetup(id: Long): Flow<Meetup?> = flowOf(meetups[id])

    override suspend fun getMeetup(id: Long): Meetup? = meetups[id]

    override suspend fun getAllMeetups(): List<Meetup> = meetups.values.toList()

    override suspend fun getAllInterests(): List<MeetupInterest> = interests.values.toList()

    override suspend fun getAllRequests(): List<MeetupRequest> = requests.values.toList()

    override suspend fun insertMeetup(meetup: Meetup): Long {
        val id = if (meetup.id != 0L) meetup.id else nextMeetupId++
        meetups[id] = meetup.copy(id = id)
        return id
    }

    override suspend fun updateMeetup(meetup: Meetup) {
        meetups[meetup.id] = meetup
    }

    override suspend fun updateMeetupStatus(id: Long, status: String) {
        val meetup = meetups[id] ?: return
        meetups[id] = meetup.copy(status = status)
    }

    override suspend fun completePastMeetups(now: Long): Int {
        var count = 0
        meetups.values.forEach { meetup ->
            val end = meetup.endAt ?: meetup.startAt
            if ((meetup.status == Meetup.STATUS_OPEN || meetup.status == Meetup.STATUS_FULL) &&
                end < now
            ) {
                meetups[meetup.id] = meetup.copy(status = Meetup.STATUS_COMPLETED)
                count++
            }
        }
        return count
    }

    override fun observeRequests(meetupId: Long): Flow<List<MeetupRequest>> =
        flowOf(requests.values.filter { it.meetupId == meetupId }.sortedBy { it.createdAt })

    override fun observeRequestDetails(meetupId: Long): Flow<List<MeetupRequestWithPet>> =
        flowOf(
            requests.values
                .filter { it.meetupId == meetupId }
                .map { MeetupRequestWithPet(it, petName = "", petSpecies = "other") }
        )

    override suspend fun getRequest(id: Long): MeetupRequest? = requests[id]

    override suspend fun getRequestByUser(meetupId: Long, requesterId: String): MeetupRequest? =
        requests.values.firstOrNull { it.meetupId == meetupId && it.requesterId == requesterId }

    override suspend fun countAccepted(meetupId: Long): Int =
        requests.values.count {
            it.meetupId == meetupId && it.status == MeetupRequest.STATUS_ACCEPTED
        }

    override suspend fun insertRequest(request: MeetupRequest): Long {
        val id = if (request.id != 0L) request.id else nextRequestId++
        requests[id] = request.copy(id = id)
        return id
    }

    override suspend fun updateRequest(request: MeetupRequest) {
        requests[request.id] = request
    }

    override suspend fun updateRequestStatus(id: Long, status: String, respondedAt: Long?) {
        val request = requests[id] ?: return
        requests[id] = request.copy(status = status, respondedAt = respondedAt)
    }

    override suspend fun rejectPendingRequests(meetupId: Long, respondedAt: Long) {
        requests.values
            .filter {
                it.meetupId == meetupId && it.status == MeetupRequest.STATUS_PENDING
            }
            .forEach { request ->
                requests[request.id] = request.copy(
                    status = MeetupRequest.STATUS_REJECTED,
                    respondedAt = respondedAt
                )
            }
    }

    override suspend fun deleteAllRequests() {
        requests.clear()
    }

    override suspend fun deleteDemoMeetups() {
        meetups.values.filter { it.ownerId.startsWith("seed-") }.forEach { meetups.remove(it.id) }
    }

    override suspend fun deleteAllMeetups() {
        meetups.clear()
    }

    override fun observeInterests(meetupId: Long): Flow<List<MeetupInterest>> =
        flowOf(interests.values.filter { it.meetupId == meetupId }.sortedBy { it.createdAt })

    override fun observeInterestDetails(
        meetupId: Long
    ): Flow<List<com.pethealth.passport.data.local.model.MeetupInterestWithPet>> =
        flowOf(
            interests.values.filter { it.meetupId == meetupId }.sortedBy { it.createdAt }
                .map { com.pethealth.passport.data.local.model.MeetupInterestWithPet(it) }
        )

    override fun observeInterestsForUser(userId: String): Flow<List<MeetupInterest>> =
        flowOf(interests.values.filter { it.userId == userId }.sortedByDescending { it.createdAt })

    override fun observeInterestDetailsForUser(
        userId: String
    ): Flow<List<com.pethealth.passport.data.local.model.MeetupInterestWithPet>> =
        flowOf(
            interests.values.filter { it.userId == userId }.sortedByDescending { it.createdAt }
                .map { com.pethealth.passport.data.local.model.MeetupInterestWithPet(it) }
        )

    override suspend fun getInterest(meetupId: Long, userId: String): MeetupInterest? =
        interests.values.firstOrNull { it.meetupId == meetupId && it.userId == userId }

    override suspend fun countInterests(meetupId: Long, status: String): Int =
        interests.values.count { it.meetupId == meetupId && it.status == status }

    override suspend fun insertInterest(interest: MeetupInterest): Long {
        val existing = getInterest(interest.meetupId, interest.userId)
        if (existing != null) throw IllegalStateException("duplicate interest")
        val id = if (interest.id != 0L) interest.id else nextInterestId++
        interests[id] = interest.copy(id = id)
        return id
    }

    override suspend fun updateInterest(interest: MeetupInterest) {
        interests[interest.id] = interest
    }

    override suspend fun deleteInterest(interest: MeetupInterest) {
        interests.remove(interest.id)
    }

    override fun observeMeetupImages(meetupId: Long): Flow<List<MeetupImage>> =
        flowOf(images.filter { it.meetupId == meetupId }.sortedWith(compareBy({ it.position }, { it.id })))

    override suspend fun getMeetupImages(meetupId: Long): List<MeetupImage> =
        images.filter { it.meetupId == meetupId }.sortedWith(compareBy({ it.position }, { it.id }))

    override suspend fun insertMeetupImages(images: List<MeetupImage>) {
        images.forEach { image ->
            val id = if (image.id != 0L) image.id else nextImageId++
            this.images.add(image.copy(id = id))
        }
    }

    override suspend fun deleteMeetupImages(meetupId: Long) {
        images.removeAll { it.meetupId == meetupId }
    }

    override suspend fun deleteAllInterests() {
        interests.clear()
    }

    override suspend fun deleteAllMeetupImages() {
        images.clear()
    }

    fun interestCount(): Int = interests.size
}

class FakeImageStorage : ImageStorage {
    val copied = mutableListOf<String>()
    val deleted = mutableListOf<String?>()

    override fun copyToInternal(uriString: String): String? {
        if (uriString.startsWith("bad")) return null
        copied.add(uriString)
        if (uriString.startsWith("stored/")) return uriString
        return "stored/$uriString"
    }

    override fun delete(uriString: String?) {
        deleted.add(uriString)
    }
}

class FakeImageReferenceChecker(
    referenced: Set<String> = emptySet()
) : ImageReferenceChecker {
    val referencedUris = referenced.toMutableSet()

    override suspend fun isReferenced(imageUri: String): Boolean {
        val normalized = imageUri.removePrefix("file://")
        return referencedUris.any { it.removePrefix("file://") == normalized }
    }
}

class FakeCommunityPostCreator : CommunityPostCreator {
    var nextId = 100L
    val calls = mutableListOf<PostCall>()

    data class PostCall(
        val content: String,
        val speciesTag: String,
        val petName: String,
        val imageUri: String?
    )

    override suspend fun createPost(
        content: String,
        speciesTag: String,
        petName: String,
        imageUri: String?
    ): Long {
        calls.add(PostCall(content, speciesTag, petName, imageUri))
        return nextId++
    }
}
