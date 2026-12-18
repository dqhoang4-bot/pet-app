package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "adoption_listings",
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
data class AdoptionListing(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val petId: Long? = null,
    val creatorUserId: String,
    val creatorName: String,
    val title: String,
    val petName: String,
    val species: String,
    val breed: String = "",
    val ageMonths: Int? = null,
    val gender: String = "unknown",
    val description: String,
    val reason: String = "",
    val requirements: String = "",
    val contactPhone: String = "",
    val contactEmail: String = "",
    val imageUri: String? = null,
    val status: String = STATUS_AVAILABLE,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt
) {
    companion object {
        const val STATUS_AVAILABLE = "available"
        const val STATUS_PENDING = "pending"
        const val STATUS_ADOPTED = "adopted"
        const val STATUS_CLOSED = "closed"
    }
}
