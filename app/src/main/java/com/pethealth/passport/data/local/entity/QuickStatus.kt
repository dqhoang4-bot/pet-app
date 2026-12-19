package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "quick_statuses",
    indices = [Index("createdAt"), Index("authorUserId")]
)
data class QuickStatus(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val authorUserId: String,
    val authorName: String,
    val petId: Long? = null,
    val petName: String = "",
    val species: String = "other",
    val statusKey: String,
    val content: String,
    val createdAt: Long = System.currentTimeMillis(),
    val imageUri: String? = null
) {
    companion object {
        const val KEY_WALKING = "walking"
        const val KEY_PLAYING = "playing"
        const val KEY_VET = "vet"
        const val KEY_LOOKING = "looking"
        const val KEY_BATHED = "bathed"
        const val KEY_EATING = "eating"
        const val KEY_SLEEPING = "sleeping"

        val PRESETS = listOf(
            KEY_WALKING, KEY_PLAYING, KEY_VET, KEY_LOOKING,
            KEY_BATHED, KEY_EATING, KEY_SLEEPING
        )
    }
}
