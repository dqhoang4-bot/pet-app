package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notifications",
    indices = [
        Index(value = ["recipientUserId", "createdAt"]),
        Index(value = ["recipientUserId", "read"])
    ]
)
data class Notification(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val recipientUserId: String,
    val actorUserId: String? = null,
    val actorName: String,
    val type: String,
    val targetType: String,
    val targetId: Long,
    val message: String,
    val read: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_REACTION = "reaction"
        const val TYPE_COMMENT = "comment"
        const val TYPE_REPLY = "reply"
        const val TYPE_MEETUP_INTEREST = "meetup_interest"

        const val TARGET_POST = "POST"
        const val TARGET_COMMENT = "COMMENT"
        const val TARGET_MEETUP = "MEETUP"
    }
}
