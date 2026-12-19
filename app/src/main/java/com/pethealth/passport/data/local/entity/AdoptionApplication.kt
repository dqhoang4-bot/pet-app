package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "adoption_applications",
    foreignKeys = [
        ForeignKey(
            entity = AdoptionListing::class,
            parentColumns = ["id"],
            childColumns = ["listingId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("listingId"),
        Index(value = ["listingId", "applicantUserId"], unique = true)
    ]
)
data class AdoptionApplication(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val listingId: Long,
    val applicantUserId: String,
    val applicantName: String,
    val contactPhone: String = "",
    val contactEmail: String = "",
    val message: String = "",
    val status: String = STATUS_PENDING,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
) {
    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_ACCEPTED = "accepted"
        const val STATUS_REJECTED = "rejected"
        const val STATUS_CANCELLED = "cancelled"
    }
}
