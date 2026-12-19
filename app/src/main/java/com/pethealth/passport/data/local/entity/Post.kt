package com.pethealth.passport.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "posts")
data class Post(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val remoteId: String? = null,
    val authorName: String,
    val petName: String = "",
    val speciesTag: String = "other",
    val content: String,
    val imageUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val likeCount: Int = 0,
    val likedByMe: Boolean = false,
    val commentCount: Int = 0,
    val pendingSync: Boolean = false,
    val petId: Long? = null,
    @ColumnInfo(defaultValue = "'public'")
    val visibility: String = VISIBILITY_PUBLIC,
    val authorUserId: String? = null,
    @ColumnInfo(defaultValue = "'post'")
    val contentType: String = CONTENT_TYPE_POST,
    val statusKey: String? = null,
    val legacyStatusId: Long? = null
) {
    val isQuickStatus: Boolean get() = contentType == CONTENT_TYPE_QUICK_STATUS

    companion object {
        const val VISIBILITY_PUBLIC = "public"
        const val VISIBILITY_PRIVATE = "private"
        val VISIBILITIES = listOf(VISIBILITY_PUBLIC, VISIBILITY_PRIVATE)

        const val CONTENT_TYPE_POST = "post"
        const val CONTENT_TYPE_QUICK_STATUS = "quick_status"
    }
}
