package com.pethealth.passport.ui.journey

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.model.PetMemoryWithImages
import com.pethealth.passport.data.repository.JourneyRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class JourneyUiState(
    val petName: String = "",
    val memories: List<PetMemoryWithImages> = emptyList(),
    val currentUserId: String = ""
)

class JourneyViewModel(
    petId: Long,
    petRepository: PetRepository,
    private val journeyRepository: JourneyRepository
) : ViewModel() {

    val state: StateFlow<JourneyUiState> = combine(
        petRepository.observePet(petId),
        journeyRepository.timeline(petId)
    ) { pet, memories ->
        JourneyUiState(
            petName = pet?.name.orEmpty(),
            memories = memories,
            currentUserId = journeyRepository.currentUserId
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        JourneyUiState(currentUserId = journeyRepository.currentUserId)
    )

    suspend fun shareMemory(memoryId: Long): Result<Long> =
        journeyRepository.shareToCommunity(memoryId)

    suspend fun deleteMemory(memoryId: Long): Result<Unit> =
        journeyRepository.deleteMemory(memoryId)
}
