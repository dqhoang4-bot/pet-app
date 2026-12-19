package com.pethealth.passport.ui.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.repository.PetRepository
import com.pethealth.passport.data.repository.StoryRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class StoryComposerViewModel(
    private val storyRepository: StoryRepository,
    petRepository: PetRepository
) : ViewModel() {
    val pets: StateFlow<List<Pet>> = petRepository.pets.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    suspend fun publish(
        imageUri: String,
        caption: String,
        petName: String,
        species: String
    ): Long = storyRepository.createStory(
        imageUri = imageUri,
        caption = caption,
        petName = petName,
        species = species
    )
}
