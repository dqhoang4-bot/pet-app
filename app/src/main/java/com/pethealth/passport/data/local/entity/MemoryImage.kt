package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "memory_images",
    foreignKeys = [
        ForeignKey(
            entity = PetMemory::class,
            parentColumns = ["id"],
            childColumns = ["memoryId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["memoryId", "position"], unique = true)
    ]
)
data class MemoryImage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val memoryId: Long,
    val imageUri: String,
    val position: Int = 0
)
