package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.PetProfileDao
import com.pethealth.passport.data.local.entity.PetProfile
import kotlinx.coroutines.flow.Flow

class PetProfileRepository(
    private val dao: PetProfileDao
) {
    val profiles: Flow<List<PetProfile>> = dao.observeAll()

    fun profile(id: Long): Flow<PetProfile?> = dao.observeById(id)

    fun profilesByOwner(ownerUserId: String): Flow<List<PetProfile>> =
        dao.observeByOwner(ownerUserId)

    suspend fun getProfile(id: Long): PetProfile? = dao.getById(id)

    suspend fun findProfileByOwner(ownerUserId: String): PetProfile? =
        dao.getByOwnerUserId(ownerUserId)

    suspend fun findProfile(ownerUserId: String, petName: String): PetProfile? =
        dao.findByOwnerAndName(ownerUserId, petName)
}
