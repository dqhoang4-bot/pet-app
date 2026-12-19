package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.TransactionRunner
import com.pethealth.passport.data.local.dao.MeetupDao
import com.pethealth.passport.data.local.dao.NotificationDao
import com.pethealth.passport.data.local.dao.PetDao
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupImage
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.entity.Notification
import com.pethealth.passport.data.local.model.MeetupInterestWithPet
import com.pethealth.passport.data.local.model.MeetupRequestWithPet
import com.pethealth.passport.data.local.model.MeetupSummary
import com.pethealth.passport.util.DirectImageStorage
import com.pethealth.passport.util.ImageStorage
import kotlinx.coroutines.flow.Flow

class MeetupRepository(
    private val dao: MeetupDao,
    private val petDao: PetDao,
    private val transactions: TransactionRunner,
    private val userIdProvider: () -> String,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val imageStorage: ImageStorage = DirectImageStorage,
    private val imageReferences: ImageReferenceChecker = ImageReferenceChecker { true },
    private val feedIndex: FeedIndexWriter = NoOpFeedIndexWriter,
    private val notificationDao: NotificationDao? = null
) {
    val currentUserId: String
        get() = userIdProvider()

    fun meetups(): Flow<List<Meetup>> = dao.observeMeetups()

    fun meetupSummaries(): Flow<List<MeetupSummary>> = dao.observeMeetupSummaries()

    fun meetup(id: Long): Flow<Meetup?> = dao.observeMeetup(id)

    fun meetupImages(meetupId: Long): Flow<List<MeetupImage>> = dao.observeMeetupImages(meetupId)

    fun requests(meetupId: Long): Flow<List<MeetupRequest>> = dao.observeRequests(meetupId)

    fun requestDetails(meetupId: Long): Flow<List<MeetupRequestWithPet>> =
        dao.observeRequestDetails(meetupId)

    fun interests(meetupId: Long): Flow<List<MeetupInterest>> = dao.observeInterests(meetupId)

    fun interestDetails(meetupId: Long): Flow<List<MeetupInterestWithPet>> =
        dao.observeInterestDetails(meetupId)

    fun userInterests(): Flow<List<MeetupInterest>> =
        dao.observeInterestsForUser(userIdProvider())

    suspend fun completePastMeetups(): Int = dao.completePastMeetups(clock())

    suspend fun createMeetup(
        hostPetId: Long,
        title: String,
        description: String,
        activity: String = Meetup.DEFAULT_ACTIVITY,
        placeName: String,
        latitude: Double?,
        longitude: Double?,
        startAt: Long,
        endAt: Long?,
        maxParticipants: Int?,
        imageUris: List<String> = emptyList(),
        eventType: String = Meetup.EVENT_TYPE_MEETUP
    ): Result<Long> = runCatching {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) throw MeetupException(MeetupError.TITLE_REQUIRED)
        val cleanPlace = placeName.trim()
        if (cleanPlace.isEmpty()) throw MeetupException(MeetupError.PLACE_REQUIRED)
        if (activity !in Meetup.ACTIVITIES) throw MeetupException(MeetupError.INVALID_ACTIVITY)
        if (eventType !in Meetup.EVENT_TYPES) throw MeetupException(MeetupError.INVALID_EVENT_TYPE)
        val now = clock()
        if (startAt <= now) throw MeetupException(MeetupError.INVALID_TIME)
        if (endAt != null && endAt <= startAt) throw MeetupException(MeetupError.INVALID_TIME)
        if (maxParticipants != null && maxParticipants < 1) {
            throw MeetupException(MeetupError.INVALID_MAX_PARTICIPANTS)
        }
        if (petDao.getById(hostPetId) == null) throw MeetupException(MeetupError.PET_NOT_FOUND)
        val stored = copyImages(imageUris)
        try {
            transactions.runInTransaction {
                val meetupId = dao.insertMeetup(
                    Meetup(
                        hostPetId = hostPetId,
                        ownerId = userIdProvider(),
                        title = cleanTitle,
                        description = description.trim(),
                        activity = activity,
                        placeName = cleanPlace,
                        latitude = latitude,
                        longitude = longitude,
                        startAt = startAt,
                        endAt = endAt,
                        maxParticipants = maxParticipants,
                        status = Meetup.STATUS_OPEN,
                        createdAt = now,
                        eventType = eventType
                    )
                )
                if (stored.isNotEmpty()) {
                    dao.insertMeetupImages(
                        stored.mapIndexed { index, uri ->
                            MeetupImage(meetupId = meetupId, imageUri = uri, position = index)
                        }
                    )
                }
                feedIndex.index(FeedItem.TYPE_MEETUP, meetupId, now)
                meetupId
            }
        } catch (t: Throwable) {
            stored.forEach { cleanupImageIfUnused(imageStorage, imageReferences, it) }
            throw t
        }
    }

    suspend fun toggleInterest(
        meetupId: Long,
        status: String = MeetupInterest.STATUS_ATTENDING,
        petId: Long? = null
    ): Result<Boolean> = runCatching {
        if (status !in MeetupInterest.STATUSES) {
            throw MeetupException(MeetupError.INVALID_ACTIVITY)
        }
        transactions.runInTransaction {
            val actorId = userIdProvider()
            val now = clock()
            val meetup = dao.getMeetup(meetupId)
                ?: throw MeetupException(MeetupError.MEETUP_NOT_FOUND)
            if (meetup.status == Meetup.STATUS_CANCELLED ||
                meetup.status == Meetup.STATUS_COMPLETED
            ) {
                throw MeetupException(MeetupError.MEETUP_CLOSED)
            }
            val existing = dao.getInterest(meetupId, actorId)
            val active: Boolean
            when {
                existing == null -> {
                    dao.insertInterest(
                        MeetupInterest(
                            meetupId = meetupId,
                            userId = actorId,
                            status = status,
                            createdAt = now,
                            updatedAt = now,
                            petId = petId
                        )
                    )
                    active = true
                }
                existing.status == status -> {
                    dao.deleteInterest(existing)
                    active = false
                }
                else -> {
                    dao.updateInterest(
                        existing.copy(status = status, updatedAt = now, petId = petId)
                    )
                    active = true
                }
            }
            if (active && meetup.ownerId != actorId) {
                notificationDao?.insert(
                    Notification(
                        recipientUserId = meetup.ownerId,
                        actorUserId = actorId,
                        actorName = "Bạn bè",
                        type = Notification.TYPE_MEETUP_INTEREST,
                        targetType = Notification.TARGET_MEETUP,
                        targetId = meetupId,
                        message = "Một người dùng quan tâm đến meetup của bạn",
                        createdAt = now
                    )
                )
            }
            active
        }
    }

    suspend fun cancelMeetup(meetupId: Long): Result<Unit> = runCatching {
        transactions.runInTransaction {
            val meetup = dao.getMeetup(meetupId)
                ?: throw MeetupException(MeetupError.MEETUP_NOT_FOUND)
            if (meetup.ownerId != userIdProvider()) throw MeetupException(MeetupError.NOT_OWNER)
            if (meetup.status != Meetup.STATUS_OPEN && meetup.status != Meetup.STATUS_FULL) {
                throw MeetupException(MeetupError.MEETUP_CLOSED)
            }
            val now = clock()
            dao.updateMeetupStatus(meetupId, Meetup.STATUS_CANCELLED)
            dao.rejectPendingRequests(meetupId, now)
            feedIndex.remove(FeedItem.TYPE_MEETUP, meetupId)
        }
    }

    suspend fun requestJoin(
        meetupId: Long,
        requesterPetId: Long,
        message: String
    ): Result<Long> = runCatching {
        transactions.runInTransaction {
            val actorId = userIdProvider()
            val meetup = dao.getMeetup(meetupId)
                ?: throw MeetupException(MeetupError.MEETUP_NOT_FOUND)
            if (meetup.ownerId == actorId) throw MeetupException(MeetupError.OWN_MEETUP)
            if (meetup.status == Meetup.STATUS_FULL) throw MeetupException(MeetupError.MEETUP_FULL)
            if (meetup.status != Meetup.STATUS_OPEN) throw MeetupException(MeetupError.MEETUP_CLOSED)
            if (petDao.getById(requesterPetId) == null) {
                throw MeetupException(MeetupError.PET_NOT_FOUND)
            }
            val existing = dao.getRequestByUser(meetupId, actorId)
            if (existing != null) throw MeetupException(MeetupError.ALREADY_REQUESTED)
            val accepted = dao.countAccepted(meetupId)
            if (meetup.maxParticipants != null && accepted >= meetup.maxParticipants) {
                throw MeetupException(MeetupError.MEETUP_FULL)
            }
            dao.insertRequest(
                MeetupRequest(
                    meetupId = meetupId,
                    requesterPetId = requesterPetId,
                    requesterId = actorId,
                    message = message.trim(),
                    status = MeetupRequest.STATUS_PENDING,
                    createdAt = clock()
                )
            )
        }
    }

    suspend fun respondToRequest(requestId: Long, accept: Boolean): Result<Unit> = runCatching {
        transactions.runInTransaction {
            val actorId = userIdProvider()
            val now = clock()
            val request = dao.getRequest(requestId)
                ?: throw MeetupException(MeetupError.REQUEST_NOT_FOUND)
            val meetup = dao.getMeetup(request.meetupId)
                ?: throw MeetupException(MeetupError.MEETUP_NOT_FOUND)
            if (meetup.ownerId != actorId) throw MeetupException(MeetupError.NOT_OWNER)
            if (request.status != MeetupRequest.STATUS_PENDING) {
                throw MeetupException(MeetupError.REQUEST_NOT_PENDING)
            }
            if (accept) {
                if (meetup.status == Meetup.STATUS_FULL) throw MeetupException(MeetupError.MEETUP_FULL)
                if (meetup.status != Meetup.STATUS_OPEN) {
                    throw MeetupException(MeetupError.MEETUP_CLOSED)
                }
                val accepted = dao.countAccepted(meetup.id)
                if (meetup.maxParticipants != null && accepted >= meetup.maxParticipants) {
                    throw MeetupException(MeetupError.MEETUP_FULL)
                }
                dao.updateRequestStatus(requestId, MeetupRequest.STATUS_ACCEPTED, now)
                val newAccepted = accepted + 1
                if (meetup.maxParticipants != null && newAccepted >= meetup.maxParticipants) {
                    dao.updateMeetupStatus(meetup.id, Meetup.STATUS_FULL)
                }
            } else {
                if (meetup.status == Meetup.STATUS_CANCELLED ||
                    meetup.status == Meetup.STATUS_COMPLETED
                ) {
                    throw MeetupException(MeetupError.MEETUP_CLOSED)
                }
                dao.updateRequestStatus(requestId, MeetupRequest.STATUS_REJECTED, now)
            }
        }
    }

    suspend fun cancelRequest(requestId: Long): Result<Unit> = runCatching {
        transactions.runInTransaction {
            val request = dao.getRequest(requestId)
                ?: throw MeetupException(MeetupError.REQUEST_NOT_FOUND)
            if (request.requesterId != userIdProvider()) {
                throw MeetupException(MeetupError.NOT_REQUESTER)
            }
            if (request.status != MeetupRequest.STATUS_PENDING) {
                throw MeetupException(MeetupError.REQUEST_NOT_PENDING)
            }
            dao.updateRequestStatus(requestId, MeetupRequest.STATUS_CANCELLED, clock())
        }
    }

    private suspend fun copyImages(uris: List<String>): List<String> {
        val clean = uris.filter { it.isNotBlank() }
        require(clean.size <= MAX_IMAGES) { "A meetup can have at most $MAX_IMAGES images" }
        val stored = mutableListOf<String>()
        try {
            clean.forEach { uri ->
                val copied = imageStorage.copyToInternal(uri)
                    ?: throw MeetupException(MeetupError.INVALID_ACTIVITY)
                stored.add(copied)
            }
        } catch (t: Throwable) {
            stored.forEach { cleanupImageIfUnused(imageStorage, imageReferences, it) }
            throw t
        }
        return stored
    }

    companion object {
        const val MAX_IMAGES = 10
    }
}
