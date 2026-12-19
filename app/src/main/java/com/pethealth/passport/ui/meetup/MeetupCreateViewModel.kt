package com.pethealth.passport.ui.meetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.repository.MeetupRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class MeetupCreateViewModel(
    private val meetupRepository: MeetupRepository,
    petRepository: PetRepository
) : ViewModel() {

    val pets: StateFlow<List<Pet>> = petRepository.pets.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    suspend fun createMeetup(
        hostPetId: Long,
        title: String,
        description: String,
        activity: String,
        placeName: String,
        startAt: Long,
        endAt: Long?,
        maxParticipants: Int? = null,
        imageUris: List<String> = emptyList(),
        eventType: String = com.pethealth.passport.data.local.entity.Meetup.EVENT_TYPE_MEETUP
    ): Result<Long> = meetupRepository.createMeetup(
        hostPetId = hostPetId,
        title = title,
        description = description,
        activity = activity,
        placeName = placeName,
        latitude = null,
        longitude = null,
        startAt = startAt,
        endAt = endAt,
        maxParticipants = maxParticipants,
        imageUris = imageUris,
        eventType = eventType
    )
}
