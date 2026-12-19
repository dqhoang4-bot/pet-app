package com.pethealth.passport.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pet_memories",
    foreignKeys = [
        ForeignKey(
            entity = Pet::class,
            parentColumns = ["id"],
            childColumns = ["petId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("petId"),
        Index(value = ["petId", "occurredAt"])
    ]
)
data class PetMemory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val petId: Long,
    val ownerId: String,
    val title: String,
    val description: String = "",
    val category: String = CATEGORY_MILESTONE,
    val occurredAt: Long,
    val privacy: String = PRIVACY_PRIVATE,
    val linkedPostId: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    companion object {
        const val CATEGORY_MILESTONE = "milestone"
        const val CATEGORY_BIRTHDAY = "birthday"
        const val CATEGORY_FIRST_EXPERIENCE = "first_experience"
        const val CATEGORY_ACHIEVEMENT = "achievement"
        const val CATEGORY_GROWTH = "growth"
        const val CATEGORY_OTHER = "other"

        val CATEGORIES = listOf(
            CATEGORY_MILESTONE,
            CATEGORY_BIRTHDAY,
            CATEGORY_FIRST_EXPERIENCE,
            CATEGORY_ACHIEVEMENT,
            CATEGORY_GROWTH,
            CATEGORY_OTHER
        )

        const val PRIVACY_PRIVATE = "private"
        const val PRIVACY_SHARED = "shared"

        val PRIVACIES = listOf(PRIVACY_PRIVATE, PRIVACY_SHARED)
    }
}
