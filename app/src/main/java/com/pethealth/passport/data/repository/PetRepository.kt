package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.PetDao
import com.pethealth.passport.data.local.entity.Pet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PetRepository(
    private val dao: PetDao,
    private val showLocalPersonalData: () -> Boolean = { true }
) {
    val pets: Flow<List<Pet>> = dao.observeAll().map { list ->
        if (showLocalPersonalData()) list.filterNot { it.isRemotePlaceholder } else emptyList()
    }

    fun observePet(id: Long): Flow<Pet?> = dao.observeById(id).map { pet ->
        if (showLocalPersonalData() && pet?.isRemotePlaceholder == false) pet else null
    }

    suspend fun getPet(id: Long): Pet? =
        if (showLocalPersonalData()) dao.getById(id)?.takeIf { !it.isRemotePlaceholder } else null

    suspend fun getAll(): List<Pet> =
        if (showLocalPersonalData()) dao.getAll().filterNot { it.isRemotePlaceholder } else emptyList()

    suspend fun save(pet: Pet): Long =
        if (pet.id == 0L) dao.insert(pet) else {
            dao.update(pet)
            pet.id
        }

    suspend fun delete(pet: Pet) = dao.delete(pet)

    suspend fun count(): Int = if (showLocalPersonalData()) dao.count() else 0
}
