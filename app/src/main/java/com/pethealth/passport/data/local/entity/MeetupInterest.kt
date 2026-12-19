package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "meetup_interests",
    foreignKeys = [
        ForeignKey(
            entity = Meetup::class,
            parentColumns = ["id"],
            childColumns = ["meetupId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("meetupId"),
        Index(value = ["meetupId", "userId"], unique = true)
    ]
)
data class MeetupInterest(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val meetupId: Long,
    val userId: String,
    val status: String = STATUS_ATTENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val petId: Long? = null
) {
    companion object {
        const val STATUS_INTERESTED = "interested"
        const val STATUS_ATTENDING = "attending"
        val STATUSES = listOf(STATUS_INTERESTED, STATUS_ATTENDING)
    }
}
