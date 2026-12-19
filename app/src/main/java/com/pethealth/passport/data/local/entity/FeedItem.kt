package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "feed_items",
    indices = [
        Index(value = ["type", "sourceId"], unique = true),
        Index("createdAt"),
        Index(value = ["type", "createdAt"])
    ]
)
data class FeedItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val type: String,
    val sourceId: Long,
    val createdAt: Long,
    val updatedAt: Long = createdAt
) {
    companion object {
        const val TYPE_POST = "POST"
        const val TYPE_MEETUP = "MEETUP"
        const val TYPE_ADOPTION = "ADOPTION"
        const val TYPE_LOST = "LOST"
        const val TYPE_FOUND = "FOUND"
        const val TYPE_QUICK_STATUS = "QUICK_STATUS"

        val ALL_TYPES = listOf(
            TYPE_POST, TYPE_MEETUP, TYPE_ADOPTION,
            TYPE_LOST, TYPE_FOUND, TYPE_QUICK_STATUS
        )
    }
}
