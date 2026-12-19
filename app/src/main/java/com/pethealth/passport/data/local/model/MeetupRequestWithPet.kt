package com.pethealth.passport.data.local.model

import androidx.room.Embedded
import com.pethealth.passport.data.local.entity.MeetupRequest

data class MeetupRequestWithPet(
    @Embedded val request: MeetupRequest,
    val petName: String,
    val petSpecies: String
)
