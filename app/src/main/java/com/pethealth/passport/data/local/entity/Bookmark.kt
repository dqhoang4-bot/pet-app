package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "bookmarks",
    foreignKeys = [
        ForeignKey(
            entity = Post::class,
            parentColumns = ["id"],
            childColumns = ["postId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("postId"),
        Index(value = ["postId", "userId"], unique = true)
    ]
)
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val postId: Long,
    val userId: String,
    val createdAt: Long = System.currentTimeMillis()
)
