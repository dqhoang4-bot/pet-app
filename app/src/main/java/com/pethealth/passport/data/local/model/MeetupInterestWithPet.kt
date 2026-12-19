package com.pethealth.passport.data.local.model

import androidx.room.Embedded
import com.pethealth.passport.data.local.entity.MeetupInterest

data class MeetupInterestWithPet(
    @Embedded val interest: MeetupInterest,
    val petName: String? = null,
    val petSpecies: String? = null
)
