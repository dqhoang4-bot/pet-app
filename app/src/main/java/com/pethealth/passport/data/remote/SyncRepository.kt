package com.pethealth.passport.data.remote

import com.pethealth.passport.data.local.AppDatabase
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.Bookmark
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.Follow
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.entity.Notification
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.PetProfile
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.Reaction
import com.pethealth.passport.data.local.entity.SyncEntity
import com.pethealth.passport.data.local.entity.SyncStates
import com.pethealth.passport.data.local.entity.SyncTypes
import com.pethealth.passport.data.repository.SettingsRepository
import java.util.UUID

data class SyncSummary(
    val available: Boolean,
    val uid: String? = null,
    val pushed: Int = 0,
    val pulled: Int = 0,
    val failed: Int = 0,
    val deletedRemote: Int = 0,
    val message: String? = null
)

private class SyncRun(
    val uid: String,
    val localUserId: String,
    val ownerName: String,
    val now: Long
) {
    var pushed: Int = 0
    var pulled: Int = 0
    var failed: Int = 0
    var deletedRemote: Int = 0
}

/**
 * Coordinates Room <-> Firestore. Room stays the UI source of truth; this class
 * only uploads local social data and pulls remote social data into Room.
 * Private health/journey data is never sent.
 */
class SyncRepository(
    private val database: AppDatabase,
    private val api: RemoteSyncApi,
    private val settings: SettingsRepository,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val syncDao = database.syncMapDao()

    suspend fun syncAll(): SyncSummary {
        val uid = api.currentUid
            ?: return SyncSummary(available = false, message = "Chưa đăng nhập tài khoản Firebase")
        if (!api.isAvailable) {
            return SyncSummary(available = false, uid = uid, message = "Firebase chưa sẵn sàng")
        }
        val linked = settings.linkedUid
        if (linked == null) {
            settings.linkedUid = uid
            settings.bindUidToDeviceData(uid)
        } else if (linked != uid && settings.localUserId == settings.deviceLocalUserId) {
            // Safety: never upload device-owner data under a different Firebase account.
            settings.ensureAccountScope(uid)
        }
        val run = SyncRun(
            uid = uid,
            localUserId = settings.localUserId,
            ownerName = settings.ownerName,
            now = clock()
        )

        api.pushProfile(uid, run.ownerName).onFailure {
            run.failed++
            android.util.Log.w("SyncRepository", "pushProfile failed: ${it.message}")
        }

        pushLocal(run)
        cleanupRemoteDeletes(run)
        pullRemote(run)

        return SyncSummary(
            available = true,
            uid = uid,
            pushed = run.pushed,
            pulled = run.pulled,
            failed = run.failed,
            deletedRemote = run.deletedRemote,
            message = if (run.failed == 0) null else "${run.failed} thao tác đồng bộ lỗi"
        )
    }

    // ---------- Upload ----------

    private suspend fun pushLocal(run: SyncRun) {
        val uid = run.uid
        val localUserId = run.localUserId
        val now = run.now

        val isDeviceOwner = settings.linkedUid == uid
        val pets = database.petDao().getAll().filter {
            isDeviceOwner && !it.isRemotePlaceholder
        }
        pets.forEach { pet ->
            val mapping = ensureMapping(SyncTypes.PET, pet.id.toString(), uid) ?: return@forEach
            val path = "pets/${mapping.remoteId}"
            saveDocument(
                run,
                SyncTypes.PET,
                pet.id.toString(),
                mapping.remoteId,
                uid,
                null,
                path,
                RemoteSyncMapper.petPayload(uid, pet, now)
            )
        }

        val profiles = database.petProfileDao().getAllProfiles()
        val ownProfiles = profiles.filter {
            it.ownerUserId == localUserId && !RemoteSyncMapper.isDemoId(it.ownerUserId)
        }
        ownProfiles.forEach { profile ->
            val mapping = ensureMapping(SyncTypes.PET_PROFILE, profile.id.toString(), uid) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.PET_PROFILE,
                profile.id.toString(),
                mapping.remoteId,
                uid,
                null,
                "petProfiles/${mapping.remoteId}",
                RemoteSyncMapper.petProfilePayload(uid, profile, now)
            )
        }

        val posts = database.communityDao().getAllPosts()
        val ownPosts = posts.filter {
            !RemoteSyncMapper.isDemoId(it.authorUserId) &&
                (it.authorUserId == localUserId ||
                    (it.authorUserId == null && it.authorName == run.ownerName))
        }
        ownPosts.forEach { post ->
            val localKey = post.id.toString()
            val wasMapped = syncDao.get(SyncTypes.POST, localKey) != null
            val mapping = ensureMapping(SyncTypes.POST, localKey, uid) ?: return@forEach
            val images = database.communityDao().getImages(post.id).map { it.imageUri }
            val payload = RemoteSyncMapper.postPayload(uid, run.ownerName, post, images, now)
                .toMutableMap()
            if (!wasMapped) {
                payload["likeCount"] = 0
                payload["commentCount"] = 0
            }
            saveDocument(
                run,
                SyncTypes.POST,
                localKey,
                mapping.remoteId,
                uid,
                null,
                "posts/${mapping.remoteId}",
                payload
            )
        }

        val comments = database.communityDao().getAllComments()
        val ownComments = comments.filter {
            it.authorUserId == localUserId && !RemoteSyncMapper.isDemoId(it.authorUserId)
        }.sortedBy { it.id }
        ownComments.forEach { comment ->
            val postMapping = syncDao.get(SyncTypes.POST, comment.postId.toString()) ?: return@forEach
            val parentRemoteId = comment.parentId?.let { parentId ->
                syncDao.get(SyncTypes.COMMENT, parentId.toString())?.remoteId
            }
            if (comment.parentId != null && parentRemoteId == null) return@forEach
            val localKey = comment.id.toString()
            val wasMapped = syncDao.get(SyncTypes.COMMENT, localKey) != null
            val mapping = ensureMapping(
                SyncTypes.COMMENT,
                localKey,
                uid,
                parentRemoteId = postMapping.remoteId
            ) ?: return@forEach
            val saved = saveDocument(
                run,
                SyncTypes.COMMENT,
                localKey,
                mapping.remoteId,
                uid,
                postMapping.remoteId,
                "posts/${postMapping.remoteId}/comments/${mapping.remoteId}",
                RemoteSyncMapper.commentPayload(uid, run.ownerName, comment, parentRemoteId, now)
            )
            if (saved && !wasMapped) {
                api.incrementPostCounter(postMapping.remoteId, "commentCount", 1)
            }
        }

        val reactions = database.reactionDao().getAllReactions()
        val ownReactions = reactions.filter {
            it.userId == localUserId && !RemoteSyncMapper.isDemoId(it.userId)
        }
        ownReactions.forEach { reaction ->
            val parentPath = when (reaction.targetType) {
                Reaction.TARGET_POST -> {
                    val postMapping = syncDao.get(SyncTypes.POST, reaction.targetId.toString())
                    postMapping?.let { "posts/${it.remoteId}" }
                }
                Reaction.TARGET_COMMENT -> {
                    val commentMapping = syncDao.get(SyncTypes.COMMENT, reaction.targetId.toString())
                    commentMapping?.parentRemoteId?.let { postRemoteId ->
                        "posts/$postRemoteId/comments/${commentMapping.remoteId}"
                    }
                }
                else -> null
            } ?: return@forEach
            val localKey = "${reaction.targetType}_${reaction.targetId}_${reaction.userId}"
            val existing = syncDao.get(SyncTypes.REACTION, localKey)
            if (existing?.syncState == SyncStates.SYNCED) return@forEach
            val mapping = ensureMapping(
                SyncTypes.REACTION,
                localKey,
                uid,
                preferredRemoteId = uid,
                parentRemoteId = parentPath
            ) ?: return@forEach
            val ok = saveDocument(
                run,
                SyncTypes.REACTION,
                localKey,
                mapping.remoteId,
                uid,
                parentPath,
                "$parentPath/reactions/$uid",
                RemoteSyncMapper.reactionPayload(uid, reaction, now)
            )
            if (ok && existing == null && reaction.targetType == Reaction.TARGET_POST) {
                val postRemoteId = parentPath.removePrefix("posts/")
                api.incrementPostCounter(postRemoteId, "likeCount", 1)
            }
        }

        val bookmarks = database.bookmarkDao().getAllBookmarks()
        val ownBookmarks = bookmarks.filter {
            it.userId == localUserId && !RemoteSyncMapper.isDemoId(it.userId)
        }
        ownBookmarks.forEach { bookmark ->
            val postMapping = syncDao.get(SyncTypes.POST, bookmark.postId.toString()) ?: return@forEach
            val localKey = "${bookmark.postId}_${bookmark.userId}"
            if (syncDao.get(SyncTypes.BOOKMARK, localKey)?.syncState == SyncStates.SYNCED) {
                return@forEach
            }
            val mapping = ensureMapping(
                SyncTypes.BOOKMARK,
                localKey,
                uid,
                preferredRemoteId = postMapping.remoteId,
                parentRemoteId = "users/$uid/bookmarks"
            ) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.BOOKMARK,
                localKey,
                mapping.remoteId,
                uid,
                "users/$uid/bookmarks",
                "users/$uid/bookmarks/${postMapping.remoteId}",
                RemoteSyncMapper.bookmarkPayload(postMapping.remoteId, now)
            )
        }

        val follows = database.followDao().getAllFollows()
        val ownFollows = follows.filter {
            it.followerUserId == localUserId && !RemoteSyncMapper.isDemoId(it.followerUserId)
        }
        ownFollows.forEach { follow ->
            val localKey = "${follow.followerUserId}_${follow.targetType}_${follow.targetId}"
            if (syncDao.get(SyncTypes.FOLLOW, localKey)?.syncState == SyncStates.SYNCED) {
                return@forEach
            }
            val resolved = resolveFollowTarget(follow, run) ?: return@forEach
            val remoteId = RemoteSyncMapper.followDocId(uid, follow.targetType, resolved.targetRemoteId)
            val mapping = ensureMapping(
                SyncTypes.FOLLOW,
                localKey,
                uid,
                preferredRemoteId = remoteId
            ) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.FOLLOW,
                localKey,
                mapping.remoteId,
                uid,
                null,
                "follows/${mapping.remoteId}",
                RemoteSyncMapper.followPayload(
                    uid,
                    follow.targetType,
                    resolved.targetRemoteId,
                    resolved.ownerRemoteUid,
                    follow.createdAt,
                    now
                )
            )
        }

        val stories = database.storyDao().getAllStories()
        val ownStories = stories.filter {
            it.authorUserId == localUserId && !RemoteSyncMapper.isDemoId(it.authorUserId)
        }
        ownStories.forEach { story ->
            val mapping = ensureMapping(SyncTypes.STORY, story.id.toString(), uid) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.STORY,
                story.id.toString(),
                mapping.remoteId,
                uid,
                null,
                "petStories/${mapping.remoteId}",
                RemoteSyncMapper.storyPayload(uid, story, now)
            )
        }

        val listings = database.adoptionDao().getAllListings()
        val ownListings = listings.filter {
            it.creatorUserId == localUserId && !RemoteSyncMapper.isDemoId(it.creatorUserId)
        }
        ownListings.forEach { listing ->
            val mapping = ensureMapping(SyncTypes.ADOPTION_LISTING, listing.id.toString(), uid)
                ?: return@forEach
            saveDocument(
                run,
                SyncTypes.ADOPTION_LISTING,
                listing.id.toString(),
                mapping.remoteId,
                uid,
                null,
                "adoptionListings/${mapping.remoteId}",
                RemoteSyncMapper.adoptionListingPayload(uid, listing, now)
            )
        }

        val applications = database.adoptionDao().getAllApplications()
        val ownListingIds = database.adoptionDao().getAllListings()
            .filter { it.creatorUserId == localUserId && !RemoteSyncMapper.isDemoId(it.creatorUserId) }
            .map { it.id }
            .toSet()
        val pushableApplications = applications.filter {
            !RemoteSyncMapper.isDemoId(it.applicantUserId) &&
                (it.applicantUserId == localUserId || it.listingId in ownListingIds)
        }
        pushableApplications.forEach { application ->
            val listingMapping = syncDao.get(
                SyncTypes.ADOPTION_LISTING,
                application.listingId.toString()
            ) ?: return@forEach
            val localId = application.id.toString()
            val existing = syncDao.get(SyncTypes.ADOPTION_APPLICATION, localId)
            val applicantUid = existing?.ownerUid
                ?: if (application.applicantUserId == localUserId) uid else application.applicantUserId
            val isOwnApplication = applicantUid == uid
            if (existing != null) {
                val remote = api.getDocument("adoptionApplications/${existing.remoteId}").getOrNull()
                if (remote != null) {
                    val remoteStatus = remote.data.remoteString("status")
                    if (remoteStatus == application.status) return@forEach
                    if (remoteStatus != AdoptionApplication.STATUS_PENDING) return@forEach
                } else if (application.status != AdoptionApplication.STATUS_PENDING) {
                    return@forEach
                }
            } else if (!isOwnApplication || application.status != AdoptionApplication.STATUS_PENDING) {
                return@forEach
            }
            val remoteId = RemoteSyncMapper.applicationDocId(listingMapping.remoteId, applicantUid)
            val mapping = ensureMapping(
                SyncTypes.ADOPTION_APPLICATION,
                localId,
                applicantUid,
                preferredRemoteId = remoteId,
                parentRemoteId = listingMapping.remoteId
            ) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.ADOPTION_APPLICATION,
                localId,
                mapping.remoteId,
                applicantUid,
                listingMapping.remoteId,
                "adoptionApplications/${mapping.remoteId}",
                RemoteSyncMapper.applicationPayload(
                    applicantUid = applicantUid,
                    listingRemoteId = listingMapping.remoteId,
                    listingOwnerUid = listingMapping.ownerUid,
                    application = application,
                    now = now
                )
            )
        }

        val reports = database.lostFoundDao().getAllReports()
        val ownReports = reports.filter {
            it.creatorUserId == localUserId && !RemoteSyncMapper.isDemoId(it.creatorUserId)
        }
        ownReports.forEach { report ->
            val mapping = ensureMapping(
                SyncTypes.LOST_FOUND_REPORT,
                report.id.toString(),
                uid
            ) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.LOST_FOUND_REPORT,
                report.id.toString(),
                mapping.remoteId,
                uid,
                null,
                "lostFoundReports/${mapping.remoteId}",
                RemoteSyncMapper.lostFoundReportPayload(uid, report, now)
            )
        }

        val sightings = database.lostFoundDao().getAllSightings()
        val ownSightings = sightings.filter {
            it.reporterUserId == localUserId && !RemoteSyncMapper.isDemoId(it.reporterUserId)
        }
        ownSightings.forEach { sighting ->
            val reportMapping = syncDao.get(
                SyncTypes.LOST_FOUND_REPORT,
                sighting.reportId.toString()
            ) ?: return@forEach
            val mapping = ensureMapping(
                SyncTypes.SIGHTING,
                sighting.id.toString(),
                uid,
                parentRemoteId = reportMapping.remoteId
            ) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.SIGHTING,
                sighting.id.toString(),
                mapping.remoteId,
                uid,
                reportMapping.remoteId,
                "lostFoundReports/${reportMapping.remoteId}/sightings/${mapping.remoteId}",
                RemoteSyncMapper.sightingPayload(uid, run.ownerName, sighting, now)
            )
        }

        val meetups = database.meetupDao().getAllMeetups()
        val ownMeetups = meetups.filter {
            it.ownerId == localUserId && !RemoteSyncMapper.isDemoId(it.ownerId)
        }
        ownMeetups.forEach { meetup ->
            val hostPetMapping = syncDao.get(SyncTypes.PET, meetup.hostPetId.toString())
            val mapping = ensureMapping(SyncTypes.EVENT, meetup.id.toString(), uid) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.EVENT,
                meetup.id.toString(),
                mapping.remoteId,
                uid,
                null,
                "events/${mapping.remoteId}",
                RemoteSyncMapper.eventPayload(uid, meetup, hostPetMapping?.remoteId, now)
            )
        }

        val interests = database.meetupDao().getAllInterests()
        val ownInterests = interests.filter {
            it.userId == localUserId && !RemoteSyncMapper.isDemoId(it.userId)
        }
        ownInterests.forEach { interest ->
            val eventMapping = syncDao.get(SyncTypes.EVENT, interest.meetupId.toString())
                ?: return@forEach
            val event = database.meetupDao().getMeetup(interest.meetupId)
            if (event != null && event.status !in listOf(Meetup.STATUS_OPEN, Meetup.STATUS_FULL)) {
                return@forEach
            }
            val petRemoteId = interest.petId?.let { petId ->
                syncDao.get(SyncTypes.PET, petId.toString())?.remoteId
            }
            val localKey = "${interest.meetupId}_${interest.userId}"
            val mapping = ensureMapping(
                SyncTypes.INTEREST,
                localKey,
                uid,
                preferredRemoteId = uid,
                parentRemoteId = eventMapping.remoteId
            ) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.INTEREST,
                localKey,
                mapping.remoteId,
                uid,
                eventMapping.remoteId,
                "events/${eventMapping.remoteId}/interests/$uid",
                RemoteSyncMapper.interestPayload(uid, interest, petRemoteId, now)
            )
        }

        val requests = database.meetupDao().getAllRequests()
        val ownRequests = requests.filter {
            it.requesterId == localUserId && !RemoteSyncMapper.isDemoId(it.requesterId)
        }
        ownRequests.forEach { request ->
            val eventMapping = syncDao.get(SyncTypes.EVENT, request.meetupId.toString())
                ?: return@forEach
            val petMapping = syncDao.get(SyncTypes.PET, request.requesterPetId.toString())
                ?: return@forEach
            val localKey = "${request.meetupId}_${request.requesterId}"
            val remoteId = RemoteSyncMapper.requestDocId(eventMapping.remoteId, uid)
            val existing = syncDao.get(SyncTypes.REQUEST, localKey)
            if (existing != null) {
                val remote = api.getDocument(
                    "events/${eventMapping.remoteId}/requests/${existing.remoteId}"
                ).getOrNull()
                if (remote != null) {
                    val remoteStatus = remote.data.remoteString("status")
                    if (remoteStatus == request.status) return@forEach
                    if (remoteStatus != MeetupRequest.STATUS_PENDING) return@forEach
                } else if (request.status != MeetupRequest.STATUS_PENDING) {
                    return@forEach
                }
            } else {
                val event = database.meetupDao().getMeetup(request.meetupId)
                if (event == null || event.status != Meetup.STATUS_OPEN) return@forEach
                if (event.ownerId == localUserId) return@forEach
                if (request.status != MeetupRequest.STATUS_PENDING || request.respondedAt != null) {
                    return@forEach
                }
            }
            val mapping = ensureMapping(
                SyncTypes.REQUEST,
                localKey,
                uid,
                preferredRemoteId = remoteId,
                parentRemoteId = eventMapping.remoteId
            ) ?: return@forEach
            saveDocument(
                run,
                SyncTypes.REQUEST,
                localKey,
                mapping.remoteId,
                uid,
                eventMapping.remoteId,
                "events/${eventMapping.remoteId}/requests/${mapping.remoteId}",
                RemoteSyncMapper.requestPayload(uid, petMapping.remoteId, request, now)
            )
        }
    }

    private data class ResolvedFollowTarget(
        val targetRemoteId: String,
        val ownerRemoteUid: String
    )

    private fun resolveLocalUser(run: SyncRun, remoteUid: String): String =
        if (remoteUid == run.uid) {
            run.localUserId
        } else {
            settings.localUserIdForUid(remoteUid) ?: remoteUid
        }

    private fun resolveRemoteUid(localId: String): String =
        settings.uidForLocalUserId(localId) ?: localId

    private suspend fun resolveFollowTarget(follow: Follow, run: SyncRun): ResolvedFollowTarget? {
        if (RemoteSyncMapper.isDemoId(follow.targetId)) return null
        if (follow.targetType == Follow.TYPE_OWNER) {
            if (follow.targetId == run.localUserId) return null
            val targetUid = resolveRemoteUid(follow.targetId)
            val ownerUid = resolveRemoteUid(follow.ownerUserId)
            if (RemoteSyncMapper.isDemoId(ownerUid)) return null
            if (targetUid == run.uid) return null
            return ResolvedFollowTarget(targetUid, ownerUid)
        }
        val profileId = follow.targetId.toLongOrNull() ?: return null
        val profileMapping = syncDao.get(SyncTypes.PET_PROFILE, profileId.toString()) ?: return null
        val profile = database.petProfileDao().getById(profileId) ?: return null
        val ownerRemote = resolveRemoteUid(profile.ownerUserId)
        if (RemoteSyncMapper.isDemoId(ownerRemote)) return null
        return ResolvedFollowTarget(profileMapping.remoteId, ownerRemote)
    }

    private suspend fun ensureMapping(
        entityType: String,
        localId: String,
        ownerUid: String,
        preferredRemoteId: String? = null,
        parentRemoteId: String? = null
    ): SyncEntity? {
        val existing = syncDao.get(entityType, localId)
        if (existing != null) {
            if (existing.ownerUid != ownerUid) return null
            val desiredRemoteId = preferredRemoteId ?: existing.remoteId
            if (existing.remoteId != desiredRemoteId || (parentRemoteId != null && existing.parentRemoteId != parentRemoteId)) {
                val updated = existing.copy(
                    remoteId = desiredRemoteId,
                    parentRemoteId = parentRemoteId ?: existing.parentRemoteId
                )
                syncDao.upsert(updated)
                return updated
            }
            return existing
        }
        val entity = SyncEntity(
            entityType = entityType,
            localId = localId,
            remoteId = preferredRemoteId ?: UUID.randomUUID().toString(),
            ownerUid = ownerUid,
            parentRemoteId = parentRemoteId,
            syncState = SyncStates.PENDING_UPLOAD
        )
        syncDao.upsert(entity)
        return entity
    }

    private suspend fun saveDocument(
        run: SyncRun,
        entityType: String,
        localId: String,
        remoteId: String,
        ownerUid: String,
        parentRemoteId: String?,
        path: String,
        payload: Map<String, Any?>
    ): Boolean {
        val result = api.setDocument(path, payload)
        if (result.isSuccess) {
            syncDao.upsert(
                SyncEntity(
                    entityType = entityType,
                    localId = localId,
                    remoteId = remoteId,
                    ownerUid = ownerUid,
                    parentRemoteId = parentRemoteId,
                    syncState = SyncStates.SYNCED,
                    remoteUpdatedAt = run.now,
                    lastSyncedAt = run.now,
                    lastError = null
                )
            )
            run.pushed++
            return true
        }
        val message = result.exceptionOrNull()?.message ?: "Upload failed"
        android.util.Log.w("SyncRepository", "upload $entityType/$localId failed: $message")
        syncDao.setState(entityType, localId, SyncStates.SYNC_ERROR, message.take(500), null)
        run.failed++
        return false
    }

    // ---------- Delete propagation (local deletions of own already-synced entities) ----------

    private suspend fun cleanupRemoteDeletes(run: SyncRun) {
        val uid = run.uid
        val localKeys: Map<String, Set<String>> = mapOf(
            SyncTypes.PET to database.petDao().getAll().map { it.id.toString() }.toSet(),
            SyncTypes.PET_PROFILE to database.petProfileDao().getAllProfiles().map { it.id.toString() }.toSet(),
            SyncTypes.POST to database.communityDao().getAllPosts().map { it.id.toString() }.toSet(),
            SyncTypes.COMMENT to database.communityDao().getAllComments().map { it.id.toString() }.toSet(),
            SyncTypes.REACTION to database.reactionDao().getAllReactions()
                .map { "${it.targetType}_${it.targetId}_${it.userId}" }.toSet(),
            SyncTypes.BOOKMARK to database.bookmarkDao().getAllBookmarks()
                .map { "${it.postId}_${it.userId}" }.toSet(),
            SyncTypes.FOLLOW to database.followDao().getAllFollows()
                .map { "${it.followerUserId}_${it.targetType}_${it.targetId}" }.toSet(),
            SyncTypes.STORY to database.storyDao().getAllStories().map { it.id.toString() }.toSet(),
            SyncTypes.ADOPTION_LISTING to database.adoptionDao().getAllListings()
                .map { it.id.toString() }.toSet(),
            SyncTypes.ADOPTION_APPLICATION to database.adoptionDao().getAllApplications()
                .map { it.id.toString() }.toSet(),
            SyncTypes.LOST_FOUND_REPORT to database.lostFoundDao().getAllReports()
                .map { it.id.toString() }.toSet(),
            SyncTypes.SIGHTING to database.lostFoundDao().getAllSightings()
                .map { it.id.toString() }.toSet(),
            SyncTypes.EVENT to database.meetupDao().getAllMeetups().map { it.id.toString() }.toSet(),
            SyncTypes.INTEREST to database.meetupDao().getAllInterests()
                .map { "${it.meetupId}_${it.userId}" }.toSet(),
            SyncTypes.REQUEST to database.meetupDao().getAllRequests()
                .map { "${it.meetupId}_${it.requesterId}" }.toSet()
        )
        localKeys.forEach { (type, existingLocalIds) ->
            val mappings = syncDao.getAll(type)
            mappings.forEach { mapping ->
                if (mapping.ownerUid != uid) return@forEach
                if (mapping.localId in existingLocalIds) return@forEach
                val path = remotePath(type, mapping, uid) ?: return@forEach
                val result = api.deleteDocument(path)
                if (result.isSuccess) {
                    syncDao.delete(type, mapping.localId)
                    run.deletedRemote++
                    if (type == SyncTypes.REACTION && mapping.localId.startsWith("${Reaction.TARGET_POST}_")) {
                        val postRemoteId = mapping.parentRemoteId?.removePrefix("posts/")
                        if (!postRemoteId.isNullOrBlank()) {
                            api.incrementPostCounter(postRemoteId, "likeCount", -1)
                        }
                    }
                    if (type == SyncTypes.COMMENT && !mapping.parentRemoteId.isNullOrBlank()) {
                        api.incrementPostCounter(mapping.parentRemoteId, "commentCount", -1)
                    }
                } else {
                    android.util.Log.w(
                        "SyncRepository",
                        "delete $type/${mapping.localId} failed: ${result.exceptionOrNull()?.message}"
                    )
                    syncDao.setState(
                        type,
                        mapping.localId,
                        SyncStates.SYNC_ERROR,
                        result.exceptionOrNull()?.message?.take(500) ?: "Delete failed",
                        mapping.lastSyncedAt
                    )
                    run.failed++
                }
            }
        }
    }

    private fun remotePath(type: String, mapping: SyncEntity, uid: String): String? = when (type) {
        SyncTypes.PET -> "pets/${mapping.remoteId}"
        SyncTypes.PET_PROFILE -> "petProfiles/${mapping.remoteId}"
        SyncTypes.POST -> "posts/${mapping.remoteId}"
        SyncTypes.COMMENT -> mapping.parentRemoteId?.let { "posts/$it/comments/${mapping.remoteId}" }
        SyncTypes.REACTION -> mapping.parentRemoteId?.let { "$it/reactions/${mapping.remoteId}" }
        SyncTypes.BOOKMARK -> "users/$uid/bookmarks/${mapping.remoteId}"
        SyncTypes.FOLLOW -> "follows/${mapping.remoteId}"
        SyncTypes.STORY -> "petStories/${mapping.remoteId}"
        SyncTypes.ADOPTION_LISTING -> "adoptionListings/${mapping.remoteId}"
        SyncTypes.ADOPTION_APPLICATION -> "adoptionApplications/${mapping.remoteId}"
        SyncTypes.LOST_FOUND_REPORT -> "lostFoundReports/${mapping.remoteId}"
        SyncTypes.SIGHTING -> mapping.parentRemoteId
            ?.let { "lostFoundReports/$it/sightings/${mapping.remoteId}" }
        SyncTypes.EVENT -> "events/${mapping.remoteId}"
        SyncTypes.INTEREST -> mapping.parentRemoteId
            ?.let { "events/$it/interests/${mapping.remoteId}" }
        SyncTypes.REQUEST -> mapping.parentRemoteId
            ?.let { "events/$it/requests/${mapping.remoteId}" }
        else -> null
    }

    // ---------- Pull ----------

    private suspend fun pullRemote(run: SyncRun) {
        pullPetProfiles(run)
        pullPosts(run)
        pullBookmarks(run)
        pullFollows(run)
        pullAdoptionListings(run)
        pullAdoptionApplications(run)
        pullOwnApplicationStatuses(run)
        pullLostFoundReports(run)
        pullEvents(run)
        pullNotifications(run)
    }

    private suspend fun registerPulledMapping(
        type: String,
        localId: String,
        remoteId: String,
        ownerUid: String,
        parentRemoteId: String? = null,
        remoteUpdatedAt: Long? = null,
        run: SyncRun
    ) {
        syncDao.upsert(
            SyncEntity(
                entityType = type,
                localId = localId,
                remoteId = remoteId,
                ownerUid = ownerUid,
                parentRemoteId = parentRemoteId,
                syncState = SyncStates.SYNCED,
                remoteUpdatedAt = remoteUpdatedAt,
                lastSyncedAt = run.now,
                lastError = null
            )
        )
    }

    private suspend fun pullPetProfiles(run: SyncRun) {
        val docs = api.queryCollection(
            collection = "petProfiles",
            orderBy = "createdAt",
            descending = true,
            limit = 100
        ).getOrNull() ?: return
        docs.forEach { doc ->
            val ownerUid = doc.data.remoteString("ownerUid")
            if (ownerUid.isBlank() || RemoteSyncMapper.isDemoId(ownerUid)) return@forEach
            val ownerUserId = resolveLocalUser(run, ownerUid)
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val existingMapping = syncDao.findByRemoteId(SyncTypes.PET_PROFILE, doc.id)
            val existing = existingMapping?.localId?.toLongOrNull()?.let {
                database.petProfileDao().getById(it)
            }
            val profile = (existing ?: PetProfile(ownerUserId = ownerUserId, ownerName = "", petName = "")).copy(
                ownerUserId = ownerUserId,
                ownerName = doc.data.remoteString("ownerName"),
                petName = doc.data.remoteString("petName", "Pet"),
                species = doc.data.remoteString("species", "other"),
                breed = doc.data.remoteString("breed"),
                bio = doc.data.remoteString("bio"),
                createdAt = if (createdAt > 0L) createdAt else run.now,
                imageUri = (doc.data["imageUrl"] as? String)?.takeIf { it.isNotBlank() }
            )
            val localId = if (existing != null) {
                database.petProfileDao().update(profile)
                existing.id
            } else {
                database.petProfileDao().insert(profile)
            }
            registerPulledMapping(
                SyncTypes.PET_PROFILE,
                localId.toString(),
                doc.id,
                ownerUid,
                null,
                createdAt,
                run
            )
            if (existing == null) run.pulled++
        }
    }

    private suspend fun pullPosts(run: SyncRun) {
        val docs = api.queryCollection(
            collection = "posts",
            filters = listOf(RemoteFilter("visibility", "public")),
            orderBy = "createdAt",
            descending = true,
            limit = 50
        ).getOrNull() ?: return
        docs.forEach { doc ->
            val authorUid = doc.data.remoteString("authorUid")
            if (authorUid.isBlank() || RemoteSyncMapper.isDemoId(authorUid)) return@forEach
            val visibility = doc.data.remoteString("visibility", "public")
            if (visibility != "public" && authorUid != run.uid) return@forEach
            val authorUserId = resolveLocalUser(run, authorUid)
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val images = doc.data.remoteStringList("imageUrls")
            val contentType = doc.data.remoteString("contentType", "post")
                .takeIf { it in listOf("post", "quick_status") } ?: "post"
            val mapping = syncDao.findByRemoteId(SyncTypes.POST, doc.id)
            val existing = mapping?.localId?.toLongOrNull()?.let { database.communityDao().getPost(it) }
                ?: database.communityDao().getPostByRemoteId(doc.id)
            val post = (existing ?: Post(authorName = "", content = "")).copy(
                remoteId = doc.id,
                authorName = doc.data.remoteString("authorName", "Pet lover"),
                petName = doc.data.remoteString("petName"),
                speciesTag = doc.data.remoteString("speciesTag", "other"),
                content = doc.data.remoteString("content"),
                imageUri = images.firstOrNull() ?: existing?.imageUri,
                createdAt = if (createdAt > 0L) createdAt else run.now,
                likeCount = doc.data.remoteLong("likeCount", 0L).toInt().coerceAtLeast(0),
                commentCount = doc.data.remoteLong("commentCount", 0L).toInt().coerceAtLeast(0),
                pendingSync = false,
                visibility = visibility,
                authorUserId = authorUserId,
                contentType = contentType,
                statusKey = doc.data["statusKey"] as? String
            )
            val localId = if (existing != null) {
                database.communityDao().updatePost(post)
                existing.id
            } else {
                val id = database.communityDao().insertPost(post)
                database.feedDao().insertIgnore(
                    FeedItem(
                        type = FeedItem.TYPE_POST,
                        sourceId = id,
                        createdAt = post.createdAt,
                        updatedAt = post.createdAt
                    )
                )
                run.pulled++
                id
            }
            registerPulledMapping(
                SyncTypes.POST,
                localId.toString(),
                doc.id,
                authorUid,
                null,
                createdAt,
                run
            )
            pullCommentsAndReactions(run, doc.id, localId)
        }
    }

    private suspend fun pullCommentsAndReactions(run: SyncRun, postRemoteId: String, localPostId: Long) {
        val comments = api.getSubCollection("posts/$postRemoteId/comments", 200).getOrNull()
        comments?.sortedBy { it.data.remoteLong("createdAt", 0L) }?.forEach { doc ->
            val authorUid = doc.data.remoteString("authorUid")
            if (authorUid.isBlank()) return@forEach
            val parentRemoteId = (doc.data["parentId"] as? String)?.takeIf { it.isNotBlank() }
            val parentLocalId = parentRemoteId?.let { parentRemote ->
                syncDao.findByRemoteId(SyncTypes.COMMENT, parentRemote)?.localId?.toLongOrNull()
            }
            if (parentRemoteId != null && parentLocalId == null) return@forEach
            val existingMapping = syncDao.findByRemoteId(SyncTypes.COMMENT, doc.id)
            val existing = existingMapping?.localId?.toLongOrNull()?.let {
                database.communityDao().getComment(it)
            }
            val comment = (existing ?: Comment(postId = localPostId, authorName = "", content = "")).copy(
                postId = localPostId,
                parentId = parentLocalId,
                authorName = doc.data.remoteString("authorName", "Pet lover"),
                content = doc.data.remoteString("content"),
                createdAt = doc.data.remoteLong("createdAt", run.now),
                authorUserId = resolveLocalUser(run, authorUid)
            )
            val localId = if (existing != null) {
                database.communityDao().updateComment(comment)
                existing.id
            } else {
                run.pulled++
                database.communityDao().insertComment(comment)
            }
            registerPulledMapping(
                SyncTypes.COMMENT,
                localId.toString(),
                doc.id,
                authorUid,
                postRemoteId,
                comment.createdAt,
                run
            )
        }

        val reactions = api.getSubCollection("posts/$postRemoteId/reactions", 100).getOrNull()
        reactions?.forEach { doc ->
            val type = doc.data.remoteString("type", Reaction.TYPE_LIKE)
                .takeIf { it == Reaction.TYPE_LIKE } ?: Reaction.TYPE_LIKE
            val localUserIdForReaction = if (doc.id == run.uid) run.localUserId else doc.id
            val existing = database.reactionDao().getReaction(
                Reaction.TARGET_POST,
                localPostId,
                localUserIdForReaction,
                type
            )
            if (existing == null) {
                database.reactionDao().insertReaction(
                    Reaction(
                        targetType = Reaction.TARGET_POST,
                        targetId = localPostId,
                        userId = localUserIdForReaction,
                        type = type,
                        createdAt = doc.data.remoteLong("createdAt", run.now)
                    )
                )
                run.pulled++
            }
            registerPulledMapping(
                SyncTypes.REACTION,
                "${Reaction.TARGET_POST}_${localPostId}_${localUserIdForReaction}",
                doc.id,
                if (doc.id == run.uid) run.uid else doc.id,
                "posts/$postRemoteId",
                doc.data.remoteLong("createdAt", run.now),
                run
            )
        }
    }

    private suspend fun pullBookmarks(run: SyncRun) {
        val docs = api.getSubCollection("users/${run.uid}/bookmarks", 100).getOrNull() ?: return
        docs.forEach { doc ->
            val postMapping = syncDao.findByRemoteId(SyncTypes.POST, doc.id) ?: return@forEach
            val localPostId = postMapping.localId.toLongOrNull() ?: return@forEach
            val existing = database.bookmarkDao().getBookmark(localPostId, run.localUserId)
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            if (existing == null) {
                database.bookmarkDao().insertBookmark(
                    Bookmark(
                        postId = localPostId,
                        userId = run.localUserId,
                        createdAt = if (createdAt > 0L) createdAt else run.now
                    )
                )
                run.pulled++
            }
            registerPulledMapping(
                SyncTypes.BOOKMARK,
                "${localPostId}_${run.localUserId}",
                doc.id,
                run.uid,
                "users/${run.uid}/bookmarks",
                createdAt,
                run
            )
        }
    }

    private suspend fun pullFollows(run: SyncRun) {
        val docs = api.queryCollection(
            collection = "follows",
            filters = listOf(RemoteFilter("followerUid", run.uid)),
            limit = 100
        ).getOrNull() ?: return
        docs.forEach { doc ->
            val targetType = doc.data.remoteString("targetType")
            val targetRemoteId = doc.data.remoteString("targetId")
            val ownerRemoteUid = doc.data.remoteString("ownerUid")
            if (targetRemoteId.isBlank()) return@forEach
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val localTargetId: String
            val localOwnerId: String
            if (targetType == Follow.TYPE_PET) {
                val profileMapping = syncDao.findByRemoteId(SyncTypes.PET_PROFILE, targetRemoteId)
                    ?: return@forEach
                localTargetId = profileMapping.localId
                localOwnerId = resolveLocalUser(run, ownerRemoteUid)
            } else {
                if (targetRemoteId == run.uid) return@forEach
                localTargetId = resolveLocalUser(run, targetRemoteId)
                localOwnerId = localTargetId
            }
            val existing = database.followDao().get(run.localUserId, targetType, localTargetId)
            if (existing == null) {
                database.followDao().insert(
                    Follow(
                        followerUserId = run.localUserId,
                        targetType = targetType,
                        targetId = localTargetId,
                        ownerUserId = localOwnerId,
                        createdAt = if (createdAt > 0L) createdAt else run.now
                    )
                )
                run.pulled++
            }
            registerPulledMapping(
                SyncTypes.FOLLOW,
                "${run.localUserId}_${targetType}_${localTargetId}",
                doc.id,
                run.uid,
                null,
                createdAt,
                run
            )
        }
    }

    private suspend fun pullAdoptionListings(run: SyncRun) {
        val docs = api.queryCollection(
            collection = "adoptionListings",
            orderBy = "createdAt",
            descending = true,
            limit = 100
        ).getOrNull() ?: return
        docs.forEach { doc ->
            val ownerUid = doc.data.remoteString("ownerUid")
            if (ownerUid.isBlank() || RemoteSyncMapper.isDemoId(ownerUid)) return@forEach
            val creatorUserId = resolveLocalUser(run, ownerUid)
            val status = doc.data.remoteString("status", "available")
                .takeIf { it in listOf("available", "adopted", "closed") } ?: "available"
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val updatedAt = doc.data.remoteLong("updatedAt", createdAt)
            val gender = doc.data.remoteString("gender", "unknown")
                .takeIf { it in listOf("male", "female", "unknown") } ?: "unknown"
            val mapping = syncDao.findByRemoteId(SyncTypes.ADOPTION_LISTING, doc.id)
            val existing = mapping?.localId?.toLongOrNull()?.let {
                database.adoptionDao().getListing(it)
            }
            val listing = (existing ?: AdoptionListing(
                creatorUserId = creatorUserId,
                creatorName = "",
                title = "",
                petName = "",
                species = "",
                description = ""
            )).copy(
                creatorUserId = creatorUserId,
                creatorName = doc.data.remoteString("ownerName", "Pet lover"),
                title = doc.data.remoteString("title", "Adoption").take(120),
                petName = doc.data.remoteString("petName", "Pet"),
                species = doc.data.remoteString("species", "other"),
                breed = doc.data.remoteString("breed"),
                ageMonths = (doc.data["ageMonths"] as? Number)?.toInt(),
                gender = gender,
                description = doc.data.remoteString("description"),
                reason = doc.data.remoteString("reason"),
                requirements = doc.data.remoteString("requirements"),
                contactPhone = doc.data.remoteString("contactPhone"),
                contactEmail = doc.data.remoteString("contactEmail"),
                imageUri = (doc.data["imageUrl"] as? String)?.takeIf { it.isNotBlank() } ?: existing?.imageUri,
                status = status,
                createdAt = if (createdAt > 0L) createdAt else run.now,
                updatedAt = if (updatedAt > 0L) updatedAt else run.now
            )
            val localId: Long = if (existing != null) {
                database.adoptionDao().updateListing(listing)
                existing.id
            } else {
                val newId = database.adoptionDao().insertListing(listing)
                run.pulled++
                newId
            }
            if (status == "available") {
                database.feedDao().insertIgnore(
                    FeedItem(
                        type = FeedItem.TYPE_ADOPTION,
                        sourceId = localId,
                        createdAt = listing.createdAt,
                        updatedAt = listing.updatedAt
                    )
                )
            } else {
                database.feedDao().deleteBySource(FeedItem.TYPE_ADOPTION, localId)
            }
            registerPulledMapping(
                SyncTypes.ADOPTION_LISTING,
                localId.toString(),
                doc.id,
                ownerUid,
                null,
                updatedAt,
                run
            )
        }
    }

    private suspend fun pullOwnApplicationStatuses(run: SyncRun) {
        val mappings = syncDao.getAll(SyncTypes.ADOPTION_APPLICATION)
            .filter { it.ownerUid == run.uid }
        mappings.forEach { mapping ->
            val localId = mapping.localId.toLongOrNull() ?: return@forEach
            val local = database.adoptionDao().getApplication(localId) ?: return@forEach
            if (local.applicantUserId != run.localUserId) return@forEach
            val remote = api.getDocument("adoptionApplications/${mapping.remoteId}").getOrNull()
                ?: return@forEach
            val status = remote.data.remoteString("status", local.status)
            val updatedAt = remote.data.remoteLong("updatedAt", local.updatedAt)
            if (status != local.status) {
                database.adoptionDao().updateApplication(
                    local.copy(status = status, updatedAt = if (updatedAt > 0L) updatedAt else run.now)
                )
                run.pulled++
            }
        }
    }

    private suspend fun pullLostFoundReports(run: SyncRun) {
        val docs = api.queryCollection(
            collection = "lostFoundReports",
            orderBy = "createdAt",
            descending = true,
            limit = 100
        ).getOrNull() ?: return
        docs.forEach { doc ->
            val ownerUid = doc.data.remoteString("ownerUid")
            if (ownerUid.isBlank() || RemoteSyncMapper.isDemoId(ownerUid)) return@forEach
            val creatorUserId = resolveLocalUser(run, ownerUid)
            val kind = doc.data.remoteString("kind", "lost").takeIf { it in listOf("lost", "found") } ?: "lost"
            val status = doc.data.remoteString("status", "active")
                .takeIf { it in listOf("active", "reunited", "closed") } ?: "active"
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val updatedAt = doc.data.remoteLong("updatedAt", createdAt)
            val mapping = syncDao.findByRemoteId(SyncTypes.LOST_FOUND_REPORT, doc.id)
            val existing = mapping?.localId?.toLongOrNull()?.let {
                database.lostFoundDao().getReport(it)
            }
            val report = (existing ?: LostFoundReport(
                kind = kind,
                creatorUserId = creatorUserId,
                petName = "",
                species = "",
                location = "",
                description = ""
            )).copy(
                kind = kind,
                status = status,
                creatorUserId = creatorUserId,
                petName = doc.data.remoteString("petName", "Pet"),
                species = doc.data.remoteString("species", "other"),
                breed = doc.data.remoteString("breed"),
                color = doc.data.remoteString("color"),
                distinguishingFeatures = doc.data.remoteString("distinguishingFeatures"),
                imageUri = (doc.data["imageUrl"] as? String)?.takeIf { it.isNotBlank() } ?: existing?.imageUri,
                location = doc.data.remoteString("location"),
                occurredAt = (doc.data["occurredAt"] as? Number)?.toLong(),
                description = doc.data.remoteString("description"),
                contactPhone = doc.data.remoteString("contactPhone"),
                contactEmail = doc.data.remoteString("contactEmail"),
                createdAt = if (createdAt > 0L) createdAt else run.now,
                updatedAt = if (updatedAt > 0L) updatedAt else run.now
            )
            val localId: Long = if (existing != null) {
                database.lostFoundDao().updateReport(report)
                existing.id
            } else {
                val newId = database.lostFoundDao().insertReport(report)
                run.pulled++
                newId
            }
            val feedType = if (kind == LostFoundReport.KIND_LOST) FeedItem.TYPE_LOST else FeedItem.TYPE_FOUND
            if (status == LostFoundReport.STATUS_ACTIVE) {
                database.feedDao().insertIgnore(
                    FeedItem(
                        type = feedType,
                        sourceId = localId,
                        createdAt = report.createdAt,
                        updatedAt = report.updatedAt
                    )
                )
            } else {
                database.feedDao().deleteBySource(FeedItem.TYPE_LOST, localId)
                database.feedDao().deleteBySource(FeedItem.TYPE_FOUND, localId)
            }
            registerPulledMapping(
                SyncTypes.LOST_FOUND_REPORT,
                localId.toString(),
                doc.id,
                ownerUid,
                null,
                updatedAt,
                run
            )
            pullSightings(run, doc.id, localId)
        }
    }

    private suspend fun pullSightings(run: SyncRun, reportRemoteId: String, localReportId: Long) {
        val docs = api.getSubCollection("lostFoundReports/$reportRemoteId/sightings", 100)
            .getOrNull() ?: return
        docs.forEach { doc ->
            val reporterUid = doc.data.remoteString("reporterUid")
            if (reporterUid.isBlank() || RemoteSyncMapper.isDemoId(reporterUid)) return@forEach
            val existingMapping = syncDao.findByRemoteId(SyncTypes.SIGHTING, doc.id)
            val existing = existingMapping?.localId?.toLongOrNull()?.let {
                database.lostFoundDao().getSighting(it)
            }
            val sighting = (existing ?: LostFoundSighting(
                reportId = localReportId,
                reporterUserId = reporterUid,
                reporterName = "",
                location = "",
                description = ""
            )).copy(
                reportId = localReportId,
                reporterUserId = resolveLocalUser(run, reporterUid),
                reporterName = doc.data.remoteString("reporterName", "Pet lover"),
                location = doc.data.remoteString("location"),
                sightedAt = (doc.data["seenAt"] as? Number)?.toLong(),
                description = doc.data.remoteString("description"),
                imageUri = (doc.data["imageUrl"] as? String)?.takeIf { it.isNotBlank() } ?: existing?.imageUri,
                contactPhone = doc.data.remoteString("contactPhone"),
                contactEmail = doc.data.remoteString("contactEmail"),
                createdAt = doc.data.remoteLong("createdAt", run.now)
            )
            val localId = if (existing != null) {
                database.lostFoundDao().updateSighting(sighting)
                existing.id
            } else {
                database.lostFoundDao().insertSighting(sighting)
                run.pulled++
            }
            registerPulledMapping(
                SyncTypes.SIGHTING,
                localId.toString(),
                doc.id,
                reporterUid,
                reportRemoteId,
                sighting.createdAt,
                run
            )
        }
    }

    private suspend fun pullAdoptionApplications(run: SyncRun) {
        val asOwner = api.queryCollection(
            collection = "adoptionApplications",
            filters = listOf(RemoteFilter("ownerUid", run.uid)),
            limit = 100
        ).getOrNull().orEmpty()
        val asApplicant = api.queryCollection(
            collection = "adoptionApplications",
            filters = listOf(RemoteFilter("applicantUid", run.uid)),
            limit = 100
        ).getOrNull().orEmpty()
        val docs = (asOwner + asApplicant).distinctBy { it.id }
        docs.forEach { doc ->
            val listingRemoteId = doc.data.remoteString("listingId")
            if (listingRemoteId.isBlank()) return@forEach
            val listingMapping = syncDao.findByRemoteId(SyncTypes.ADOPTION_LISTING, listingRemoteId)
                ?: return@forEach
            val localListingId = listingMapping.localId.toLongOrNull() ?: return@forEach
            val applicantUid = doc.data.remoteString("applicantUid")
            if (applicantUid.isBlank() || RemoteSyncMapper.isDemoId(applicantUid)) return@forEach
            val applicantLocalId = resolveLocalUser(run, applicantUid)
            val status = doc.data.remoteString("status", "pending")
                .takeIf { it in listOf("pending", "accepted", "rejected", "cancelled") } ?: "pending"
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val updatedAt = doc.data.remoteLong("updatedAt", createdAt)
            val existing = database.adoptionDao().getApplicationByApplicant(
                localListingId,
                applicantLocalId
            )
            val application = (existing ?: AdoptionApplication(
                listingId = localListingId,
                applicantUserId = applicantLocalId,
                applicantName = "",
                status = status,
                createdAt = if (createdAt > 0L) createdAt else run.now,
                updatedAt = if (updatedAt > 0L) updatedAt else run.now
            )).copy(
                listingId = localListingId,
                applicantUserId = applicantLocalId,
                applicantName = doc.data.remoteString("applicantName", "Pet lover"),
                contactPhone = doc.data.remoteString("contactPhone"),
                contactEmail = doc.data.remoteString("contactEmail"),
                message = doc.data.remoteString("message"),
                status = status,
                createdAt = if (createdAt > 0L) createdAt else run.now,
                updatedAt = if (updatedAt > 0L) updatedAt else run.now
            )
            val localId: Long = if (existing != null) {
                database.adoptionDao().updateApplication(application)
                existing.id
            } else {
                val newId = database.adoptionDao().insertApplication(application)
                run.pulled++
                newId
            }
            registerPulledMapping(
                SyncTypes.ADOPTION_APPLICATION,
                localId.toString(),
                doc.id,
                applicantUid,
                listingRemoteId,
                updatedAt,
                run
            )
        }
    }

    private suspend fun resolveOrCreateRemotePet(
        run: SyncRun,
        remotePetId: String,
        ownerUid: String
    ): Long? {
        if (remotePetId.isBlank()) return null
        val existing = syncDao.findByRemoteId(SyncTypes.PET, remotePetId)
        if (existing != null) return existing.localId.toLongOrNull()
        val placeholderId = database.petDao().insert(
            Pet(
                name = "Thú cưng",
                species = "other",
                ownerName = "",
                createdAt = run.now,
                isRemotePlaceholder = true
            )
        )
        syncDao.upsert(
            SyncEntity(
                entityType = SyncTypes.PET,
                localId = placeholderId.toString(),
                remoteId = remotePetId,
                ownerUid = ownerUid.ifBlank { "remote" },
                parentRemoteId = null,
                syncState = SyncStates.SYNCED,
                remoteUpdatedAt = run.now,
                lastSyncedAt = run.now,
                lastError = null
            )
        )
        return placeholderId
    }

    private suspend fun pullEvents(run: SyncRun) {
        val docs = api.queryCollection(
            collection = "events",
            orderBy = "startAt",
            descending = false,
            limit = 100
        ).getOrNull() ?: return
        docs.forEach { doc ->
            val ownerUid = doc.data.remoteString("ownerUid")
            if (ownerUid.isBlank() || RemoteSyncMapper.isDemoId(ownerUid)) return@forEach
            val ownerId = resolveLocalUser(run, ownerUid)
            val hostPetRemote = (doc.data["hostPetId"] as? String)?.takeIf { it.isNotBlank() }
            val hostPetId = hostPetRemote?.let { resolveOrCreateRemotePet(run, it, ownerUid) }
                ?: resolveOrCreateRemotePet(run, "event-host-${doc.id}", ownerUid)
                ?: return@forEach
            val status = doc.data.remoteString("status", "open")
                .takeIf { it in listOf("open", "full", "cancelled", "completed") } ?: "open"
            val eventType = doc.data.remoteString("eventType", "meetup").takeIf {
                it in listOf("meetup", "workshop", "competition", "gathering", "other")
            } ?: "meetup"
            val activity = doc.data.remoteString("activity", "walk").takeIf {
                it in listOf("walk", "play", "socialize", "other")
            } ?: "other"
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val startAt = doc.data.remoteLong("startAt", nowOr(createdAt, run.now))
            val mapping = syncDao.findByRemoteId(SyncTypes.EVENT, doc.id)
            val existing = mapping?.localId?.toLongOrNull()?.let {
                database.meetupDao().getMeetup(it)
            }
            val event = (existing ?: Meetup(
                hostPetId = hostPetId,
                ownerId = ownerId,
                title = "",
                placeName = "",
                startAt = if (startAt > 0L) startAt else run.now
            )).copy(
                hostPetId = hostPetId,
                ownerId = ownerId,
                title = doc.data.remoteString("title", "Event").take(120),
                description = doc.data.remoteString("description"),
                activity = activity,
                placeName = doc.data.remoteString("placeName"),
                latitude = (doc.data["latitude"] as? Number)?.toDouble(),
                longitude = (doc.data["longitude"] as? Number)?.toDouble(),
                startAt = if (startAt > 0L) startAt else run.now,
                endAt = (doc.data["endAt"] as? Number)?.toLong(),
                maxParticipants = (doc.data["maxParticipants"] as? Number)?.toInt(),
                status = status,
                createdAt = if (createdAt > 0L) createdAt else run.now,
                eventType = eventType
            )
            val localId: Long = if (existing != null) {
                database.meetupDao().updateMeetup(event)
                existing.id
            } else {
                val newId = database.meetupDao().insertMeetup(event)
                database.feedDao().insertIgnore(
                    FeedItem(
                        type = FeedItem.TYPE_MEETUP,
                        sourceId = newId,
                        createdAt = event.createdAt,
                        updatedAt = event.createdAt
                    )
                )
                run.pulled++
                newId
            }
            registerPulledMapping(
                SyncTypes.EVENT,
                localId.toString(),
                doc.id,
                ownerUid,
                null,
                createdAt,
                run
            )
            pullEventInterests(run, doc.id, localId)
            pullEventRequests(run, doc.id, localId)
        }
    }

    private fun nowOr(value: Long, fallback: Long): Long = if (value > 0L) value else fallback

    private suspend fun pullEventInterests(run: SyncRun, eventRemoteId: String, localEventId: Long) {
        val docs = api.getSubCollection("events/$eventRemoteId/interests", 200).getOrNull() ?: return
        docs.forEach { doc ->
            val remoteUserId = doc.id.takeIf { it.isNotBlank() } ?: return@forEach
            val localUser = resolveLocalUser(run, remoteUserId)
            val status = doc.data.remoteString("status", "attending")
                .takeIf { it in listOf("interested", "attending") } ?: "attending"
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val updatedAt = doc.data.remoteLong("updatedAt", createdAt)
            val petRemoteId = (doc.data["petId"] as? String)?.takeIf { it.isNotBlank() }
            val petLocalId = petRemoteId?.let { resolveOrCreateRemotePet(run, it, remoteUserId) }
            val existing = database.meetupDao().getInterest(localEventId, localUser)
            if (existing != null) {
                database.meetupDao().updateInterest(
                    existing.copy(
                        status = status,
                        updatedAt = if (updatedAt > 0L) updatedAt else run.now,
                        petId = petLocalId
                    )
                )
            } else {
                database.meetupDao().insertInterest(
                    MeetupInterest(
                        meetupId = localEventId,
                        userId = localUser,
                        status = status,
                        createdAt = if (createdAt > 0L) createdAt else run.now,
                        updatedAt = if (updatedAt > 0L) updatedAt else run.now,
                        petId = petLocalId
                    )
                )
                run.pulled++
            }
            registerPulledMapping(
                SyncTypes.INTEREST,
                "${localEventId}_${localUser}",
                doc.id,
                remoteUserId,
                eventRemoteId,
                createdAt,
                run
            )
        }
    }

    private suspend fun pullEventRequests(run: SyncRun, eventRemoteId: String, localEventId: Long) {
        val docs = api.getSubCollection("events/$eventRemoteId/requests", 200).getOrNull() ?: return
        docs.forEach { doc ->
            val requesterUid = doc.data.remoteString("requesterUid")
            if (requesterUid.isBlank() || RemoteSyncMapper.isDemoId(requesterUid)) return@forEach
            val requesterLocal = resolveLocalUser(run, requesterUid)
            val petRemoteId = doc.data.remoteString("requesterPetId")
            val petLocalId = resolveOrCreateRemotePet(
                run,
                petRemoteId.ifBlank { "request-pet-${doc.id}" },
                requesterUid
            ) ?: return@forEach
            val message = doc.data.remoteString("message")
            val status = doc.data.remoteString("status", "pending")
                .takeIf { it in listOf("pending", "accepted", "rejected", "cancelled") } ?: "pending"
            val createdAt = doc.data.remoteLong("createdAt", run.now)
            val respondedAt = (doc.data["respondedAt"] as? Number)?.toLong()
            val existing = database.meetupDao().getRequestByUser(localEventId, requesterLocal)
            val request = (existing ?: MeetupRequest(
                meetupId = localEventId,
                requesterPetId = petLocalId,
                requesterId = requesterLocal,
                message = message,
                status = status,
                createdAt = if (createdAt > 0L) createdAt else run.now,
                respondedAt = respondedAt
            )).copy(
                meetupId = localEventId,
                requesterPetId = petLocalId,
                requesterId = requesterLocal,
                message = message,
                status = status,
                createdAt = if (createdAt > 0L) createdAt else run.now,
                respondedAt = respondedAt
            )
            val localId: Long = if (existing != null) {
                database.meetupDao().updateRequest(request)
                existing.id
            } else {
                val newId = database.meetupDao().insertRequest(request)
                run.pulled++
                newId
            }
            registerPulledMapping(
                SyncTypes.REQUEST,
                "${localEventId}_${requesterLocal}",
                doc.id,
                requesterUid,
                eventRemoteId,
                createdAt,
                run
            )
        }
    }

    private suspend fun pullNotifications(run: SyncRun) {
        val docs = api.getSubCollection("users/${run.uid}/notifications", 100).getOrNull() ?: return
        docs.sortedBy { it.data.remoteLong("createdAt", 0L) }.forEach { doc ->
            val existing = syncDao.findByRemoteId(SyncTypes.NOTIFICATION, doc.id)
            if (existing != null) return@forEach
            val notification = Notification(
                recipientUserId = run.localUserId,
                actorUserId = doc.data.remoteString("actorUid")
                    .takeIf { it.isNotBlank() }
                    ?.let { resolveLocalUser(run, it) },
                actorName = doc.data.remoteString("actorName", "Pet lover"),
                type = doc.data.remoteString("type", Notification.TYPE_REACTION),
                targetType = doc.data.remoteString("targetType", Notification.TARGET_POST),
                targetId = doc.data.remoteString("targetId").toLongOrNull() ?: 0L,
                message = doc.data.remoteString("message"),
                read = doc.data.remoteBool("read"),
                createdAt = doc.data.remoteLong("createdAt", run.now)
            )
            val localId = database.notificationDao().insert(notification)
            registerPulledMapping(
                SyncTypes.NOTIFICATION,
                localId.toString(),
                doc.id,
                run.uid,
                "users/${run.uid}/notifications",
                notification.createdAt,
                run
            )
            run.pulled++
        }
    }
}
