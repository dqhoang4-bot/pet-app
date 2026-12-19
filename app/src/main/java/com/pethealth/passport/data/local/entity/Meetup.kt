package com.pethealth.passport.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "meetups",
    foreignKeys = [
        ForeignKey(
            entity = Pet::class,
            parentColumns = ["id"],
            childColumns = ["hostPetId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("hostPetId"),
        Index("status"),
        Index(value = ["status", "startAt"])
    ]
)
data class Meetup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val hostPetId: Long,
    val ownerId: String,
    val title: String,
    val description: String = "",
    val activity: String = DEFAULT_ACTIVITY,
    val placeName: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val startAt: Long,
    val endAt: Long? = null,
    val maxParticipants: Int? = null,
    val status: String = STATUS_OPEN,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'meetup'")
    val eventType: String = EVENT_TYPE_MEETUP
) {
    companion object {
        const val STATUS_OPEN = "open"
        const val STATUS_FULL = "full"
        const val STATUS_CANCELLED = "cancelled"
        const val STATUS_COMPLETED = "completed"

        const val ACTIVITY_WALK = "walk"
        const val ACTIVITY_PLAY = "play"
        const val ACTIVITY_SOCIALIZE = "socialize"
        const val ACTIVITY_OTHER = "other"
        const val DEFAULT_ACTIVITY = ACTIVITY_WALK

        val ACTIVITIES = listOf(
            ACTIVITY_WALK,
            ACTIVITY_PLAY,
            ACTIVITY_SOCIALIZE,
            ACTIVITY_OTHER
        )

        const val EVENT_TYPE_MEETUP = "meetup"
        const val EVENT_TYPE_WORKSHOP = "workshop"
        const val EVENT_TYPE_COMPETITION = "competition"
        const val EVENT_TYPE_GATHERING = "gathering"
        const val EVENT_TYPE_OTHER = "other"

        val EVENT_TYPES = listOf(
            EVENT_TYPE_MEETUP,
            EVENT_TYPE_WORKSHOP,
            EVENT_TYPE_COMPETITION,
            EVENT_TYPE_GATHERING,
            EVENT_TYPE_OTHER
        )
    }
}
