package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "lost_found_sightings",
    foreignKeys = [
        ForeignKey(
            entity = LostFoundReport::class,
            parentColumns = ["id"],
            childColumns = ["reportId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("reportId")]
)
data class LostFoundSighting(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val reportId: Long,
    val reporterUserId: String,
    val reporterName: String,
    val location: String,
    val sightedAt: Long? = null,
    val description: String,
    val imageUri: String? = null,
    val contactPhone: String = "",
    val contactEmail: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
