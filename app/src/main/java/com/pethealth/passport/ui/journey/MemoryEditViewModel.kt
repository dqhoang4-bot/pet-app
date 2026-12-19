package com.pethealth.passport.ui.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.model.PetMemoryWithImages
import com.pethealth.passport.data.repository.JourneyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class MemoryEditViewModel(
    private val petId: Long,
    private val memoryId: Long,
    private val journeyRepository: JourneyRepository
) : ViewModel() {

    private val emptyState = MutableStateFlow<PetMemoryWithImages?>(null)

    val memory: StateFlow<PetMemoryWithImages?> =
        if (memoryId > 0L) {
            journeyRepository.memory(memoryId).stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(5_000),
                null
            )
        } else {
            emptyState.asStateFlow()
        }

    suspend fun save(
        title: String,
        description: String,
        category: String,
        occurredAt: Long,
        privacy: String,
        imageUris: List<String>
    ): Result<Long> =
        if (memoryId == 0L) {
            journeyRepository.createMemory(
                petId = petId,
                title = title,
                description = description,
                category = category,
                occurredAt = occurredAt,
                privacy = privacy,
                imageUris = imageUris
            )
        } else {
            journeyRepository.updateMemory(
                memoryId = memoryId,
                title = title,
                description = description,
                category = category,
                occurredAt = occurredAt,
                privacy = privacy,
                imageUris = imageUris
            ).map { memoryId }
        }

    suspend fun delete(): Result<Unit> = journeyRepository.deleteMemory(memoryId)
}
