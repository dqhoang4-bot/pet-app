package com.pethealth.passport.ui.meetup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.repository.MeetupRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class QuickMeetupViewModel(
    private val meetupRepository: MeetupRepository,
    petRepository: PetRepository
) : ViewModel() {

    val pets: StateFlow<List<Pet>> = petRepository.pets.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    suspend fun create(
        hostPetId: Long,
        title: String,
        place: String,
        activity: String,
        startAt: Long
    ): Result<Long> = meetupRepository.createMeetup(
        hostPetId = hostPetId,
        title = title,
        description = "",
        activity = activity,
        placeName = place,
        latitude = null,
        longitude = null,
        startAt = startAt,
        endAt = null,
        maxParticipants = null,
        imageUris = emptyList(),
        eventType = Meetup.EVENT_TYPE_MEETUP
    )

    companion object {
        fun quickStartOptions(now: Long = System.currentTimeMillis()): List<Long> {
            val hour = 60 * 60 * 1000L
            val cal = java.util.Calendar.getInstance().apply { timeInMillis = now }
            cal.set(java.util.Calendar.HOUR_OF_DAY, 19)
            cal.set(java.util.Calendar.MINUTE, 0)
            cal.set(java.util.Calendar.SECOND, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            if (cal.timeInMillis <= now + hour) {
                cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
            val tonight = cal.timeInMillis
            cal.add(java.util.Calendar.DAY_OF_YEAR, 1)
            cal.set(java.util.Calendar.HOUR_OF_DAY, 9)
            val tomorrowMorning = cal.timeInMillis
            return listOf(now + hour, tonight, tomorrowMorning)
        }
    }
}
