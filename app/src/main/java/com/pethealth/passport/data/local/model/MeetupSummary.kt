package com.pethealth.passport.data.local.model

import androidx.room.Embedded
import com.pethealth.passport.data.local.entity.Meetup

data class MeetupSummary(
    @Embedded val meetup: Meetup,
    val hostPetName: String,
    val hostSpecies: String,
    val acceptedCount: Int,
    val attendingCount: Int = 0,
    val interestedCount: Int = 0
)
