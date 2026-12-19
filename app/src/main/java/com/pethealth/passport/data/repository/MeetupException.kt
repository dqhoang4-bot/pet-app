package com.pethealth.passport.data.repository

enum class MeetupError {
    MEETUP_NOT_FOUND,
    NOT_OWNER,
    OWN_MEETUP,
    MEETUP_CLOSED,
    MEETUP_FULL,
    ALREADY_REQUESTED,
    REQUEST_NOT_FOUND,
    REQUEST_NOT_PENDING,
    NOT_REQUESTER,
    PET_NOT_FOUND,
    TITLE_REQUIRED,
    PLACE_REQUIRED,
    INVALID_TIME,
    INVALID_MAX_PARTICIPANTS,
    INVALID_ACTIVITY,
    INVALID_EVENT_TYPE
}

class MeetupException(val error: MeetupError) : Exception(error.name)
