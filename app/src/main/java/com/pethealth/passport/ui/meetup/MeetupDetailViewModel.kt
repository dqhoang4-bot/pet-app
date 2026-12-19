package com.pethealth.passport.ui.meetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupImage
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.model.MeetupInterestWithPet
import com.pethealth.passport.data.local.model.MeetupRequestWithPet
import com.pethealth.passport.data.repository.MeetupRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MeetupDetailUiState(
    val meetup: Meetup? = null,
    val hostPet: Pet? = null,
    val images: List<MeetupImage> = emptyList(),
    val interestDetails: List<MeetupInterestWithPet> = emptyList(),
    val attendingPetNames: List<String> = emptyList(),
    val legacyAttendingPetNames: List<String> = emptyList(),
    val myInterest: MeetupInterest? = null,
    val attendingCount: Int = 0,
    val interestedCount: Int = 0,
    val legacyRequests: List<MeetupRequestWithPet> = emptyList(),
    val pets: List<Pet> = emptyList(),
    val currentUserId: String = ""
)

class MeetupDetailViewModel(
    private val meetupId: Long,
    private val meetupRepository: MeetupRepository,
    petRepository: PetRepository
) : ViewModel() {

    val state: StateFlow<MeetupDetailUiState> = combine(
        meetupRepository.meetup(meetupId),
        meetupRepository.meetupImages(meetupId),
        meetupRepository.interestDetails(meetupId),
        petRepository.pets,
        meetupRepository.requestDetails(meetupId)
    ) { meetup, images, details, pets, legacyRequests ->
        val userId = meetupRepository.currentUserId
        val interests = details.map { it.interest }
        MeetupDetailUiState(
            meetup = meetup,
            hostPet = meetup?.let { value -> pets.firstOrNull { it.id == value.hostPetId } },
            images = images,
            interestDetails = details,
            attendingPetNames = details
                .filter { it.interest.status == MeetupInterest.STATUS_ATTENDING }
                .mapNotNull { it.petName }
                .filter { it.isNotBlank() }
                .distinct(),
            legacyAttendingPetNames = legacyRequests
                .filter { it.request.status == com.pethealth.passport.data.local.entity.MeetupRequest.STATUS_ACCEPTED }
                .mapNotNull { req ->
                    pets.firstOrNull { it.id == req.request.requesterPetId }?.name
                }
                .distinct(),
            myInterest = interests.firstOrNull { it.userId == userId },
            attendingCount = interests.count { it.status == MeetupInterest.STATUS_ATTENDING },
            interestedCount = interests.count { it.status == MeetupInterest.STATUS_INTERESTED },
            legacyRequests = legacyRequests,
            pets = pets,
            currentUserId = userId
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MeetupDetailUiState(currentUserId = meetupRepository.currentUserId)
    )

    init {
        viewModelScope.launch { meetupRepository.completePastMeetups() }
    }

    suspend fun toggleInterest(status: String, petId: Long? = null): Result<Boolean> =
        meetupRepository.toggleInterest(meetupId, status, petId)

    suspend fun cancelMeetup(): Result<Unit> = meetupRepository.cancelMeetup(meetupId)
}
