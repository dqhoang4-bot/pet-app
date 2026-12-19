package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.pethealth.passport.data.local.entity.PetProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface PetProfileDao {
    @Query("SELECT * FROM pet_profiles ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<PetProfile>>

    @Query("SELECT * FROM pet_profiles WHERE id = :id")
    fun observeById(id: Long): Flow<PetProfile?>

    @Query("SELECT * FROM pet_profiles WHERE id = :id")
    suspend fun getById(id: Long): PetProfile?

    @Query("SELECT * FROM pet_profiles ORDER BY id ASC")
    suspend fun getAllProfiles(): List<PetProfile>

    @Query("SELECT * FROM pet_profiles WHERE ownerUserId = :ownerUserId ORDER BY id ASC")
    fun observeByOwner(ownerUserId: String): Flow<List<PetProfile>>

    @Query("SELECT * FROM pet_profiles WHERE ownerUserId = :ownerUserId LIMIT 1")
    suspend fun getByOwnerUserId(ownerUserId: String): PetProfile?

    @Query(
        "SELECT * FROM pet_profiles WHERE ownerUserId = :ownerUserId AND petName = :petName LIMIT 1"
    )
    suspend fun findByOwnerAndName(ownerUserId: String, petName: String): PetProfile?

    @Insert
    suspend fun insert(profile: PetProfile): Long

    @Update
    suspend fun update(profile: PetProfile)

    @Query("DELETE FROM pet_profiles WHERE ownerUserId LIKE 'seed-%'")
    suspend fun deleteDemoProfiles()

    @Query("DELETE FROM pet_profiles")
    suspend fun deleteAll()
}
