package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.pethealth.passport.data.local.entity.MemoryImage
import com.pethealth.passport.data.local.entity.PetMemory
import com.pethealth.passport.data.local.model.PetMemoryWithImages
import kotlinx.coroutines.flow.Flow

@Dao
interface JourneyDao {
    @Transaction
    @Query(
        "SELECT * FROM pet_memories WHERE petId = :petId " +
            "ORDER BY occurredAt DESC, createdAt DESC, id DESC"
    )
    fun observeTimeline(petId: Long): Flow<List<PetMemoryWithImages>>

    @Transaction
    @Query("SELECT * FROM pet_memories WHERE id = :id")
    fun observeMemory(id: Long): Flow<PetMemoryWithImages?>

    @Query("SELECT * FROM pet_memories WHERE id = :id")
    suspend fun getMemory(id: Long): PetMemory?

    @Query("SELECT * FROM memory_images WHERE memoryId = :memoryId ORDER BY position ASC, id ASC")
    suspend fun getImages(memoryId: Long): List<MemoryImage>

    @Insert
    suspend fun insertMemory(memory: PetMemory): Long

    @Update
    suspend fun updateMemory(memory: PetMemory)

    @Query("DELETE FROM pet_memories WHERE id = :id")
    suspend fun deleteMemoryById(id: Long)

    @Insert
    suspend fun insertImages(images: List<MemoryImage>)

    @Query("DELETE FROM memory_images WHERE memoryId = :memoryId")
    suspend fun deleteImages(memoryId: Long)

    @Query(
        "UPDATE pet_memories SET linkedPostId = :postId, privacy = :privacy, updatedAt = :updatedAt " +
            "WHERE id = :id"
    )
    suspend fun markShared(id: Long, postId: Long, privacy: String, updatedAt: Long)

    @Query("DELETE FROM pet_memories")
    suspend fun deleteAllMemories()

    @Query("DELETE FROM memory_images")
    suspend fun deleteAllImages()
}
