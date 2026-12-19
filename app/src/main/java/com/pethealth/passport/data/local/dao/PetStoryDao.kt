package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import com.pethealth.passport.data.local.entity.PetStory
import kotlinx.coroutines.flow.Flow

@Dao
interface PetStoryDao {
    @Query("SELECT * FROM pet_stories ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<PetStory>>

    @Query("SELECT * FROM pet_stories WHERE id = :id")
    suspend fun get(id: Long): PetStory?

    @Query("SELECT * FROM pet_stories ORDER BY id ASC")
    suspend fun getAllStories(): List<PetStory>

    @Insert
    suspend fun insert(story: PetStory): Long

    @Delete
    suspend fun delete(story: PetStory)

    @Query("DELETE FROM pet_stories WHERE authorUserId LIKE 'seed-%'")
    suspend fun deleteDemoStories()

    @Query("DELETE FROM pet_stories")
    suspend fun deleteAll()
}
