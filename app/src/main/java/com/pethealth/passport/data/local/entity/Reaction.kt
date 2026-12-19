package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "reactions",
    indices = [
        Index(value = ["targetType", "targetId"]),
        Index(value = ["targetType", "targetId", "userId"], unique = true)
    ]
)
data class Reaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetType: String,
    val targetId: Long,
    val userId: String,
    val type: String = TYPE_LIKE,
    val createdAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val TARGET_POST = "POST"
        const val TARGET_COMMENT = "COMMENT"
        const val TARGET_STORY = "STORY"
        const val TARGET_QUICK_STATUS = "QUICK_STATUS"
        const val TYPE_LIKE = "like"
    }
}
