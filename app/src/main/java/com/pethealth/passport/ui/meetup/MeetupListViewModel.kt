package com.pethealth.passport.ui.meetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.model.MeetupSummary
import com.pethealth.passport.data.repository.MeetupException
import com.pethealth.passport.data.repository.MeetupError
import com.pethealth.passport.data.repository.MeetupRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MeetupListMode {
    DISCOVERY,
    MY_EVENTS,
    MY_PARTICIPATION;

    companion object {
        fun fromKey(key: String?): MeetupListMode = when (key) {
            "my_events" -> MY_EVENTS
            "my_participation" -> MY_PARTICIPATION
            else -> DISCOVERY
        }
    }
}

data class MeetupListUiState(
    val meetups: List<MeetupSummary> = emptyList(),
    val currentUserId: String = "",
    val eventTypeFilter: String? = null,
    val mode: MeetupListMode = MeetupListMode.DISCOVERY
)

class MeetupListViewModel(
    private val meetupRepository: MeetupRepository,
    private val petRepository: PetRepository,
    private val mode: MeetupListMode = MeetupListMode.DISCOVERY
) : ViewModel() {

    private val eventTypeFilter = MutableStateFlow<String?>(null)

    val state: StateFlow<MeetupListUiState> = combine(
        meetupRepository.meetupSummaries(),
        meetupRepository.userInterests(),
        eventTypeFilter
    ) { summaries, interests, typeFilter ->
        val userId = meetupRepository.currentUserId
        val participatingIds = interests.map { it.meetupId }.toSet()
        val filtered = summaries.filter { item ->
            val typeMatches = typeFilter == null || item.meetup.eventType == typeFilter
            val modeMatches = when (mode) {
                MeetupListMode.DISCOVERY -> true
                MeetupListMode.MY_EVENTS -> item.meetup.ownerId == userId
                MeetupListMode.MY_PARTICIPATION -> item.meetup.id in participatingIds
            }
            typeMatches && modeMatches
        }
        MeetupListUiState(
            meetups = filtered,
            currentUserId = userId,
            eventTypeFilter = typeFilter,
            mode = mode
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        MeetupListUiState(currentUserId = meetupRepository.currentUserId, mode = mode)
    )

    fun setEventTypeFilter(type: String?) {
        eventTypeFilter.value = type
    }

    suspend fun quickCreate(
        title: String,
        placeName: String,
        activity: String = Meetup.ACTIVITY_WALK
    ): Result<Long> {
        val pet = petRepository.pets.first().firstOrNull()
            ?: return Result.failure(MeetupException(MeetupError.PET_NOT_FOUND))
        val now = System.currentTimeMillis()
        return meetupRepository.createMeetup(
            hostPetId = pet.id,
            title = title,
            description = "",
            activity = activity,
            placeName = placeName,
            latitude = null,
            longitude = null,
            startAt = now + 60 * 60 * 1000L,
            endAt = null,
            maxParticipants = null,
            imageUris = emptyList(),
            eventType = Meetup.EVENT_TYPE_MEETUP
        )
    }

    init {
        viewModelScope.launch { meetupRepository.completePastMeetups() }
    }
}
