package com.pethealth.passport.ui.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.repository.CommunityRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class QuickStatusViewModel(
    private val communityRepository: CommunityRepository,
    petRepository: PetRepository
) : ViewModel() {
    val pets: StateFlow<List<Pet>> = petRepository.pets.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    suspend fun publish(
        statusKey: String,
        content: String,
        petId: Long?,
        petName: String,
        species: String,
        imageUri: String? = null
    ): Long = communityRepository.createPost(
        content = content,
        speciesTag = species,
        petName = petName,
        imageUris = listOfNotNull(imageUri),
        petId = petId,
        visibility = Post.VISIBILITY_PUBLIC,
        contentType = Post.CONTENT_TYPE_QUICK_STATUS,
        statusKey = statusKey
    )
}
