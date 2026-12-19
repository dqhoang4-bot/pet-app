package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pet_stories",
    indices = [Index("expiresAt"), Index("authorUserId")]
)
data class PetStory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val authorUserId: String,
    val authorName: String,
    val petName: String = "",
    val species: String = "other",
    val imageUri: String = "",
    val caption: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = createdAt + DURATION_MS
) {
    companion object {
        const val DURATION_MS = 24 * 60 * 60 * 1000L
    }
}
