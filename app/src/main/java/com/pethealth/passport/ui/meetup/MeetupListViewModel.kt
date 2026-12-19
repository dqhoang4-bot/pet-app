package com.pethealth.passport.ui.meetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.model.MeetupSummary
import com.pethealth.passport.data.repository.MeetupRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MeetupListUiState(
    val meetups: List<MeetupSummary> = emptyList(),
    val currentUserId: String = ""
)

class MeetupListViewModel(
    private val meetupRepository: MeetupRepository
) : ViewModel() {

    val state: StateFlow<MeetupListUiState> = meetupRepository.meetupSummaries()
        .map { MeetupListUiState(meetups = it, currentUserId = meetupRepository.currentUserId) }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            MeetupListUiState(currentUserId = meetupRepository.currentUserId)
        )

    init {
        viewModelScope.launch { meetupRepository.completePastMeetups() }
    }
}
