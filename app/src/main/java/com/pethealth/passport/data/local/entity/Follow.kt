package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "follows",
    indices = [
        Index("ownerUserId"),
        Index(value = ["targetType", "targetId"]),
        Index(value = ["followerUserId", "targetType", "targetId"], unique = true)
    ]
)
data class Follow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val followerUserId: String,
    val targetType: String = TYPE_OWNER,
    val targetId: String,
    val ownerUserId: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val TYPE_OWNER = "OWNER"
        const val TYPE_PET = "PET"
    }
}
