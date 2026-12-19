package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "meetup_requests",
    foreignKeys = [
        ForeignKey(
            entity = Meetup::class,
            parentColumns = ["id"],
            childColumns = ["meetupId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Pet::class,
            parentColumns = ["id"],
            childColumns = ["requesterPetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("meetupId"),
        Index("requesterPetId"),
        Index(value = ["meetupId", "requesterId"], unique = true)
    ]
)
data class MeetupRequest(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val meetupId: Long,
    val requesterPetId: Long,
    val requesterId: String,
    val message: String = "",
    val status: String = STATUS_PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val respondedAt: Long? = null
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_REJECTED = "rejected"
        const val STATUS_CANCELLED = "cancelled"
    }
}
