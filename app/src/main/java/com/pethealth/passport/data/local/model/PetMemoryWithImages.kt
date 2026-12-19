package com.pethealth.passport.data.local.model

import androidx.room.Embedded
import androidx.room.Relation
import com.pethealth.passport.data.local.entity.MemoryImage
import com.pethealth.passport.data.local.entity.PetMemory

data class PetMemoryWithImages(
    @Embedded val memory: PetMemory,
    @Relation(parentColumn = "id", entityColumn = "memoryId")
    val images: List<MemoryImage>
)
