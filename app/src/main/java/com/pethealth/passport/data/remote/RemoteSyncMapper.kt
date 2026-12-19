package com.pethealth.passport.data.remote

import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.Comment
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

/**
 * Maps Room entities to Firestore documents that satisfy firestore/firestore.rules.
 * Pure functions so payload validity can be unit tested without Firebase.
 */
object RemoteSyncMapper {

    fun isDemoId(id: String?): Boolean = id?.startsWith("seed-") == true

    private fun timeOrNow(value: Long, now: Long): Long =
        if (value > 0L) value else now

    private fun clean(value: String?, maxLen: Int, fallback: String = ""): String {
        val trimmed = value?.trim().orEmpty()
        return (if (trimmed.isEmpty()) fallback else trimmed).take(maxLen)
    }

    private fun cleanAllowEmpty(value: String?, maxLen: Int): String =
        value.orEmpty().take(maxLen)

    fun petPayload(uid: String, pet: Pet, now: Long = System.currentTimeMillis()): Map<String, Any?> {
        val gender = pet.gender.takeIf { it in listOf("male", "female", "unknown") } ?: "unknown"
        val payload = mutableMapOf<String, Any?>(
            "ownerUid" to uid,
            "name" to clean(pet.name, 80, "Pet"),
            "species" to clean(pet.species, 40, "other"),
            "breed" to cleanAllowEmpty(pet.breed, 80),
            "gender" to gender,
            "birthDate" to pet.birthDate.coerceAtLeast(0L),
            "weightKg" to pet.weightKg.coerceIn(0.0, 1000.0),
            "color" to cleanAllowEmpty(pet.color, 40),
            "ownerName" to cleanAllowEmpty(pet.ownerName, 80),
            "createdAt" to timeOrNow(pet.createdAt, now)
        )
        if (!pet.photoUri.isNullOrBlank()) {
            payload["photoUrl"] = pet.photoUri.take(2048)
        }
        return payload
    }

    fun petProfilePayload(
        uid: String,
        profile: PetProfile,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val payload = mutableMapOf<String, Any?>(
            "ownerUid" to uid,
            "ownerName" to cleanAllowEmpty(profile.ownerName, 80),
            "petName" to clean(profile.petName, 80, "Pet"),
            "species" to clean(profile.species, 40, "other"),
            "breed" to cleanAllowEmpty(profile.breed, 80),
            "bio" to cleanAllowEmpty(profile.bio, 500),
            "createdAt" to timeOrNow(profile.createdAt, now)
        )
        if (!profile.imageUri.isNullOrBlank()) {
            payload["imageUrl"] = profile.imageUri.take(2048)
        }
        return payload
    }

    fun postPayload(
        uid: String,
        authorName: String,
        post: Post,
        imageUris: List<String>,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val images = (imageUris + listOfNotNull(post.imageUri))
            .filter { it.isNotBlank() }
            .distinct()
            .take(6)
            .map { it.take(2048) }
        val contentType = post.contentType.takeIf { it in listOf("post", "quick_status") } ?: "post"
        val visibility = post.visibility.takeIf { it in listOf("public", "private") } ?: "public"
        val content = post.content.take(5000).let { raw ->
            if (raw.isBlank() && images.isEmpty()) "..." else raw
        }
        val payload = mutableMapOf<String, Any?>(
            "authorUid" to uid,
            "authorName" to clean(authorName, 80, "Pet lover"),
            "petName" to cleanAllowEmpty(post.petName, 80),
            "speciesTag" to clean(post.speciesTag, 40, "other"),
            "content" to content,
            "contentType" to contentType,
            "visibility" to visibility,
            "createdAt" to timeOrNow(post.createdAt, now)
        )
        if (images.isNotEmpty()) {
            payload["imageUrls"] = images
        }
        post.statusKey?.takeIf { it.isNotBlank() }?.let {
            payload["statusKey"] = it.take(64)
        }
        return payload
    }

    fun commentPayload(
        uid: String,
        authorName: String,
        comment: Comment,
        parentRemoteId: String?,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val payload = mutableMapOf<String, Any?>(
            "authorUid" to uid,
            "authorName" to clean(authorName, 80, "Pet lover"),
            "content" to clean(comment.content, 2000, "..."),
            "createdAt" to timeOrNow(comment.createdAt, now)
        )
        if (!parentRemoteId.isNullOrBlank()) {
            payload["parentId"] = parentRemoteId.take(128)
        } else {
            payload["parentId"] = null
        }
        return payload
    }

    fun reactionPayload(
        uid: String,
        reaction: Reaction,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> = mapOf(
        "userId" to uid,
        "type" to Reaction.TYPE_LIKE,
        "createdAt" to timeOrNow(reaction.createdAt, now)
    )

    fun bookmarkPayload(postRemoteId: String, now: Long = System.currentTimeMillis()): Map<String, Any?> =
        mapOf(
            "postId" to postRemoteId.take(128),
            "createdAt" to now
        )

    fun followDocId(uid: String, targetType: String, targetRemoteId: String): String =
        "${uid}_${targetType}_${targetRemoteId}"

    fun followPayload(
        uid: String,
        targetType: String,
        targetRemoteId: String,
        ownerRemoteUid: String,
        createdAt: Long,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> = mapOf(
        "followerUid" to uid,
        "targetType" to (targetType.takeIf { it in listOf(Follow.TYPE_OWNER, Follow.TYPE_PET) } ?: Follow.TYPE_OWNER),
        "targetId" to targetRemoteId.take(128),
        "ownerUid" to ownerRemoteUid.take(128),
        "createdAt" to timeOrNow(createdAt, now)
    )

    fun storyPayload(
        uid: String,
        story: PetStory,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val createdAt = timeOrNow(story.createdAt, now)
        val expiresAt = story.expiresAt
            .coerceAtLeast(createdAt + 1L)
            .coerceAtMost(createdAt + PetStory.DURATION_MS)
        return mapOf(
            "authorUid" to uid,
            "authorName" to clean(story.authorName, 80, "Pet lover"),
            "petName" to cleanAllowEmpty(story.petName, 80),
            "species" to clean(story.species, 40, "other"),
            "imageUrl" to story.imageUri.take(2048),
            "caption" to cleanAllowEmpty(story.caption, 500),
            "createdAt" to createdAt,
            "expiresAt" to expiresAt
        )
    }

    fun adoptionListingPayload(
        uid: String,
        listing: AdoptionListing,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val gender = listing.gender.takeIf { it in listOf("male", "female", "unknown") } ?: "unknown"
        val status = listing.status
            .takeIf { it in listOf("available", "adopted", "closed") } ?: "available"
        val payload = mutableMapOf<String, Any?>(
            "ownerUid" to uid,
            "ownerName" to clean(listing.creatorName, 80, "Pet lover"),
            "title" to clean(listing.title, 120, "Adoption"),
            "petName" to clean(listing.petName, 80, "Pet"),
            "species" to clean(listing.species, 40, "other"),
            "breed" to cleanAllowEmpty(listing.breed, 80),
            "gender" to gender,
            "description" to clean(listing.description, 3000, "..."),
            "reason" to cleanAllowEmpty(listing.reason, 1000),
            "requirements" to cleanAllowEmpty(listing.requirements, 1000),
            "contactPhone" to cleanAllowEmpty(listing.contactPhone, 30),
            "contactEmail" to cleanAllowEmpty(listing.contactEmail, 120),
            "status" to status,
            "createdAt" to timeOrNow(listing.createdAt, now),
            "updatedAt" to timeOrNow(listing.updatedAt, now)
        )
        listing.ageMonths?.let { if (it in 0..600) payload["ageMonths"] = it }
        if (!listing.imageUri.isNullOrBlank()) {
            payload["imageUrl"] = listing.imageUri.take(2048)
        }
        return payload
    }

    fun applicationDocId(listingRemoteId: String, applicantUid: String): String =
        "${listingRemoteId}_${applicantUid}"

    fun applicationPayload(
        applicantUid: String,
        listingRemoteId: String,
        listingOwnerUid: String,
        application: AdoptionApplication,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val status = application.status
            .takeIf { it in listOf("pending", "accepted", "rejected", "cancelled") } ?: "pending"
        return mapOf(
            "listingId" to listingRemoteId.take(128),
            "ownerUid" to listingOwnerUid.take(128),
            "applicantUid" to applicantUid,
            "applicantName" to clean(application.applicantName, 80, "Pet lover"),
            "contactPhone" to cleanAllowEmpty(application.contactPhone, 30),
            "contactEmail" to cleanAllowEmpty(application.contactEmail, 120),
            "message" to cleanAllowEmpty(application.message, 1000),
            "status" to status,
            "createdAt" to timeOrNow(application.createdAt, now),
            "updatedAt" to timeOrNow(application.updatedAt, now)
        )
    }

    fun lostFoundReportPayload(
        uid: String,
        report: LostFoundReport,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val kind = report.kind.takeIf { it in listOf("lost", "found") } ?: "lost"
        val status = report.status
            .takeIf { it in listOf("active", "reunited", "closed") } ?: "active"
        val payload = mutableMapOf<String, Any?>(
            "ownerUid" to uid,
            "kind" to kind,
            "status" to status,
            "petName" to clean(report.petName, 80, "Pet"),
            "species" to clean(report.species, 40, "other"),
            "breed" to cleanAllowEmpty(report.breed, 80),
            "color" to cleanAllowEmpty(report.color, 40),
            "distinguishingFeatures" to cleanAllowEmpty(report.distinguishingFeatures, 1000),
            "location" to clean(report.location, 200, "Unknown"),
            "description" to clean(report.description, 2000, "..."),
            "contactPhone" to cleanAllowEmpty(report.contactPhone, 30),
            "contactEmail" to cleanAllowEmpty(report.contactEmail, 120),
            "createdAt" to timeOrNow(report.createdAt, now),
            "updatedAt" to timeOrNow(report.updatedAt, now)
        )
        report.occurredAt?.let { if (it > 0L) payload["occurredAt"] = it }
        if (!report.imageUri.isNullOrBlank()) {
            payload["imageUrl"] = report.imageUri.take(2048)
        }
        return payload
    }

    fun sightingPayload(
        uid: String,
        reporterName: String,
        sighting: LostFoundSighting,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val payload = mutableMapOf<String, Any?>(
            "reporterUid" to uid,
            "reporterName" to clean(reporterName, 80, "Pet lover"),
            "description" to clean(sighting.description, 2000, "..."),
            "location" to cleanAllowEmpty(sighting.location, 200),
            "contactPhone" to cleanAllowEmpty(sighting.contactPhone, 30),
            "contactEmail" to cleanAllowEmpty(sighting.contactEmail, 120),
            "createdAt" to timeOrNow(sighting.createdAt, now)
        )
        sighting.sightedAt?.let { if (it > 0L) payload["seenAt"] = it }
        if (!sighting.imageUri.isNullOrBlank()) {
            payload["imageUrl"] = sighting.imageUri.take(2048)
        }
        return payload
    }

    fun eventPayload(
        uid: String,
        event: Meetup,
        hostPetRemoteId: String?,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val status = event.status
            .takeIf { it in listOf("open", "full", "cancelled", "completed") } ?: "open"
        val eventType = event.eventType.takeIf {
            it in listOf("meetup", "workshop", "competition", "gathering", "other")
        } ?: "meetup"
        val activity = event.activity.takeIf {
            it in listOf("walk", "play", "socialize", "other")
        } ?: "other"
        val startAt = timeOrNow(event.startAt, now)
        val payload = mutableMapOf<String, Any?>(
            "ownerUid" to uid,
            "title" to clean(event.title, 120, "Event"),
            "description" to cleanAllowEmpty(event.description, 2000),
            "activity" to activity,
            "placeName" to clean(event.placeName, 200, "Unknown"),
            "startAt" to startAt,
            "status" to status,
            "eventType" to eventType,
            "createdAt" to timeOrNow(event.createdAt, now)
        )
        if (!hostPetRemoteId.isNullOrBlank()) payload["hostPetId"] = hostPetRemoteId.take(128)
        event.latitude?.let { if (it in -90.0..90.0) payload["latitude"] = it }
        event.longitude?.let { if (it in -180.0..180.0) payload["longitude"] = it }
        event.endAt?.let { if (it > 0L) payload["endAt"] = it.coerceAtLeast(startAt + 1L) }
        event.maxParticipants?.let { if (it in 1..10000) payload["maxParticipants"] = it }
        return payload
    }

    fun interestPayload(
        uid: String,
        interest: MeetupInterest,
        petRemoteId: String?,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val status = interest.status
            .takeIf { it in listOf("interested", "attending") } ?: "attending"
        val payload = mutableMapOf<String, Any?>(
            "userId" to uid,
            "status" to status,
            "createdAt" to timeOrNow(interest.createdAt, now),
            "updatedAt" to timeOrNow(interest.updatedAt, now)
        )
        if (!petRemoteId.isNullOrBlank()) payload["petId"] = petRemoteId.take(128)
        return payload
    }

    fun requestDocId(eventRemoteId: String, requesterUid: String): String =
        "${eventRemoteId}_${requesterUid}"

    fun requestPayload(
        uid: String,
        requesterPetRemoteId: String,
        request: MeetupRequest,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val status = request.status
            .takeIf { it in listOf("pending", "accepted", "rejected", "cancelled") } ?: "pending"
        val payload = mutableMapOf<String, Any?>(
            "requesterUid" to uid,
            "requesterPetId" to requesterPetRemoteId.take(128),
            "message" to cleanAllowEmpty(request.message, 1000),
            "status" to status,
            "createdAt" to timeOrNow(request.createdAt, now)
        )
        request.respondedAt?.let { if (it > 0L) payload["respondedAt"] = it }
        return payload
    }

    fun notificationPayload(
        actorUid: String,
        actorName: String,
        recipientUid: String,
        targetRemoteId: String,
        notification: Notification,
        now: Long = System.currentTimeMillis()
    ): Map<String, Any?> {
        val type = notification.type.takeIf {
            it in listOf(
                "reaction", "comment", "reply", "meetup_interest", "follow",
                "adoption_application", "adoption_status", "lost_found_sighting",
                "event_request", "event_status"
            )
        } ?: "reaction"
        val targetType = notification.targetType.takeIf {
            it in listOf(
                "POST", "COMMENT", "MEETUP", "EVENT", "PET", "OWNER",
                "ADOPTION_LISTING", "LOST_FOUND_REPORT", "SIGHTING", "USER"
            )
        } ?: "POST"
        return mapOf(
            "recipientUid" to recipientUid.take(128),
            "actorUid" to actorUid,
            "actorName" to clean(actorName, 80, "Pet lover"),
            "type" to type,
            "targetType" to targetType,
            "targetId" to targetRemoteId.take(128),
            "message" to clean(notification.message, 500, "..."),
            "read" to false,
            "createdAt" to timeOrNow(notification.createdAt, now)
        )
    }
}
