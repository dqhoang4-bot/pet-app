package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pet_profiles",
    indices = [Index("ownerUserId")]
)
data class PetProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val ownerUserId: String,
    val ownerName: String,
    val petName: String,
    val species: String = "other",
    val breed: String = "",
    val bio: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val imageUri: String? = null
)
