package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "meetup_images",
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
        Index(value = ["meetupId", "position"], unique = true)
    ]
)
data class MeetupImage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val meetupId: Long,
    val imageUri: String,
    val position: Int = 0
)
