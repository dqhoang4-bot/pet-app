package com.pethealth.passport.data.repository

enum class JourneyError {
    PET_NOT_FOUND,
    MEMORY_NOT_FOUND,
    TITLE_REQUIRED,
    INVALID_DATE,
    INVALID_CATEGORY,
    INVALID_PRIVACY,
    IMAGE_COPY_FAILED,
    NOT_OWNER,
    ALREADY_SHARED
}

class JourneyException(val error: JourneyError) : Exception(error.name)
