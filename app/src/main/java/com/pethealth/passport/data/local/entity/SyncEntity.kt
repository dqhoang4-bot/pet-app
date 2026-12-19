package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index

object SyncTypes {
    const val PET = "PET"
    const val PET_PROFILE = "PET_PROFILE"
    const val POST = "POST"
    const val COMMENT = "COMMENT"
    const val REACTION = "REACTION"
    const val BOOKMARK = "BOOKMARK"
    const val FOLLOW = "FOLLOW"
    const val STORY = "STORY"
    const val ADOPTION_LISTING = "ADOPTION_LISTING"
    const val ADOPTION_APPLICATION = "ADOPTION_APPLICATION"
    const val LOST_FOUND_REPORT = "LOST_FOUND_REPORT"
    const val SIGHTING = "SIGHTING"
    const val EVENT = "EVENT"
    const val INTEREST = "INTEREST"
    const val REQUEST = "REQUEST"
    const val NOTIFICATION = "NOTIFICATION"
}

object SyncStates {
    const val PENDING_UPLOAD = "PENDING_UPLOAD"
    const val SYNCED = "SYNCED"
    const val SYNC_ERROR = "SYNC_ERROR"
    const val PENDING_DELETE = "PENDING_DELETE"
}

@Entity(
    tableName = "sync_entities",
    primaryKeys = ["entityType", "localId"],
    indices = [
        Index(value = ["entityType", "remoteId"]),
        Index(value = ["ownerUid"])
    ]
)
data class SyncEntity(
    val entityType: String,
    val localId: String,
    val remoteId: String,
    val ownerUid: String,
    val parentRemoteId: String? = null,
    val syncState: String = SyncStates.PENDING_UPLOAD,
    val remoteUpdatedAt: Long? = null,
    val lastSyncedAt: Long? = null,
    val lastError: String? = null
)
