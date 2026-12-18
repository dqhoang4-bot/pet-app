package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "lost_found_reports",
    foreignKeys = [
        ForeignKey(
            entity = Pet::class,
            parentColumns = ["id"],
            childColumns = ["petId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("petId")]
)
data class LostFoundReport(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val kind: String,
    val status: String = STATUS_ACTIVE,
    val petId: Long? = null,
    val creatorUserId: String,
    val petName: String,
    val species: String,
    val breed: String = "",
    val color: String = "",
    val distinguishingFeatures: String = "",
    val imageUri: String? = null,
    val location: String,
    val occurredAt: Long? = null,
    val description: String,
    val contactPhone: String = "",
    val contactEmail: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
) {
    companion object {
        const val KIND_LOST = "lost"
        const val KIND_FOUND = "found"

        const val STATUS_ACTIVE = "active"
        const val STATUS_REUNITED = "reunited"
        const val STATUS_CLOSED = "closed"
    }
}
