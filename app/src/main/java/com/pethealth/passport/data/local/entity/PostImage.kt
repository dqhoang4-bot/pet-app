package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "post_images",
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
        Index(value = ["postId", "position"], unique = true)
    ]
)
data class PostImage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val postId: Long,
    val imageUri: String,
    val position: Int = 0
)
