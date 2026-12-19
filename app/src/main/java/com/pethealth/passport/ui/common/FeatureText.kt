package com.pethealth.passport.ui.common

import android.content.Context
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import coil.load
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupRequest
import com.pethealth.passport.data.local.entity.PetMemory
import com.pethealth.passport.data.repository.JourneyError
import com.pethealth.passport.data.repository.JourneyException
import com.pethealth.passport.data.repository.MeetupError
import com.pethealth.passport.data.repository.MeetupException
import java.io.File

fun ImageView.loadLocalImage(
    uri: String,
    @DrawableRes placeholder: Int = R.drawable.bg_image_placeholder
) {
    val raw = uri.removePrefix("file://")
    val data: Any = if (raw.startsWith("content://") ||
        raw.startsWith("android.resource://") ||
        raw.startsWith("http://") ||
        raw.startsWith("https://")
    ) {
        uri
    } else {
        File(raw)
    }
    load(data) {
        crossfade(true)
        this.placeholder(placeholder)
        error(placeholder)
    }
}

fun Throwable.featureMessage(context: Context): String = when (this) {
    is JourneyException -> context.getString(error.messageRes())
    is MeetupException -> context.getString(error.messageRes())
    else -> context.getString(R.string.feature_error_generic)
}

@StringRes
fun JourneyError.messageRes(): Int = when (this) {
    JourneyError.PET_NOT_FOUND -> R.string.feature_pet_not_found
    JourneyError.MEMORY_NOT_FOUND -> R.string.memory_error_not_found
    JourneyError.TITLE_REQUIRED -> R.string.memory_title_required
    JourneyError.INVALID_DATE -> R.string.memory_date_invalid
    JourneyError.INVALID_CATEGORY -> R.string.memory_error_invalid
    JourneyError.INVALID_PRIVACY -> R.string.memory_error_invalid
    JourneyError.IMAGE_COPY_FAILED -> R.string.memory_error_image
    JourneyError.NOT_OWNER -> R.string.feature_not_owner
    JourneyError.ALREADY_SHARED -> R.string.memory_already_shared
}

@StringRes
fun MeetupError.messageRes(): Int = when (this) {
    MeetupError.MEETUP_NOT_FOUND -> R.string.meetup_error_not_found
    MeetupError.NOT_OWNER -> R.string.feature_not_owner
    MeetupError.OWN_MEETUP -> R.string.meetup_join_own
    MeetupError.MEETUP_CLOSED -> R.string.meetup_join_closed
    MeetupError.MEETUP_FULL -> R.string.meetup_join_full
    MeetupError.ALREADY_REQUESTED -> R.string.meetup_join_duplicate
    MeetupError.REQUEST_NOT_FOUND -> R.string.meetup_error_request_not_found
    MeetupError.REQUEST_NOT_PENDING -> R.string.meetup_error_request_not_pending
    MeetupError.NOT_REQUESTER -> R.string.meetup_error_not_requester
    MeetupError.PET_NOT_FOUND -> R.string.feature_pet_not_found
    MeetupError.TITLE_REQUIRED -> R.string.meetup_name_required
    MeetupError.PLACE_REQUIRED -> R.string.meetup_place_required
    MeetupError.INVALID_TIME -> R.string.meetup_time_invalid
    MeetupError.INVALID_MAX_PARTICIPANTS -> R.string.meetup_max_invalid
    MeetupError.INVALID_ACTIVITY -> R.string.feature_error_generic
    MeetupError.INVALID_EVENT_TYPE -> R.string.event_type_invalid
}

fun eventTypeLabel(context: Context, key: String): String = context.getString(
    when (key) {
        Meetup.EVENT_TYPE_WORKSHOP -> R.string.event_type_workshop
        Meetup.EVENT_TYPE_COMPETITION -> R.string.event_type_competition
        Meetup.EVENT_TYPE_GATHERING -> R.string.event_type_gathering
        Meetup.EVENT_TYPE_OTHER -> R.string.event_type_other
        else -> R.string.event_type_meetup
    }
)

fun eventTypeLabels(context: Context): List<String> =
    Meetup.EVENT_TYPES.map { eventTypeLabel(context, it) }

fun quickStatusLabel(context: Context, key: String): String = context.getString(
    when (key) {
        com.pethealth.passport.data.local.entity.QuickStatus.KEY_WALKING ->
            R.string.quick_status_walking
        com.pethealth.passport.data.local.entity.QuickStatus.KEY_PLAYING ->
            R.string.quick_status_playing
        com.pethealth.passport.data.local.entity.QuickStatus.KEY_VET ->
            R.string.quick_status_vet
        com.pethealth.passport.data.local.entity.QuickStatus.KEY_LOOKING ->
            R.string.quick_status_looking
        com.pethealth.passport.data.local.entity.QuickStatus.KEY_BATHED ->
            R.string.quick_status_bathed
        com.pethealth.passport.data.local.entity.QuickStatus.KEY_EATING ->
            R.string.quick_status_eating
        else -> R.string.quick_status_sleeping
    }
)

fun memoryCategoryLabel(context: Context, key: String): String = context.getString(
    when (key) {
        PetMemory.CATEGORY_MILESTONE -> R.string.memory_cat_milestone
        PetMemory.CATEGORY_BIRTHDAY -> R.string.memory_cat_birthday
        PetMemory.CATEGORY_FIRST_EXPERIENCE -> R.string.memory_cat_first_experience
        PetMemory.CATEGORY_ACHIEVEMENT -> R.string.memory_cat_achievement
        PetMemory.CATEGORY_GROWTH -> R.string.memory_cat_growth
        else -> R.string.memory_cat_other
    }
)

fun memoryCategoryLabels(context: Context): List<String> =
    PetMemory.CATEGORIES.map { memoryCategoryLabel(context, it) }

fun memoryPrivacyLabel(context: Context, key: String): String = context.getString(
    if (key == PetMemory.PRIVACY_SHARED) {
        R.string.memory_privacy_shared
    } else {
        R.string.memory_privacy_private
    }
)

fun memoryPrivacyLabels(context: Context): List<String> =
    PetMemory.PRIVACIES.map { memoryPrivacyLabel(context, it) }

fun meetupActivityLabel(context: Context, key: String): String = context.getString(
    when (key) {
        Meetup.ACTIVITY_WALK -> R.string.meetup_activity_walk
        Meetup.ACTIVITY_PLAY -> R.string.meetup_activity_play
        Meetup.ACTIVITY_SOCIALIZE -> R.string.meetup_activity_socialize
        else -> R.string.meetup_activity_other
    }
)

fun meetupActivityLabels(context: Context): List<String> =
    Meetup.ACTIVITIES.map { meetupActivityLabel(context, it) }

fun meetupStatusLabel(context: Context, status: String): String = context.getString(
    when (status) {
        Meetup.STATUS_OPEN -> R.string.meetup_status_open
        Meetup.STATUS_FULL -> R.string.meetup_status_full
        Meetup.STATUS_CANCELLED -> R.string.meetup_status_cancelled
        Meetup.STATUS_COMPLETED -> R.string.meetup_status_completed
        else -> R.string.meetup_status_open
    }
)

fun meetupRequestStatusLabel(context: Context, status: String): String = context.getString(
    when (status) {
        MeetupRequest.STATUS_PENDING -> R.string.meetup_request_pending
        MeetupRequest.STATUS_ACCEPTED -> R.string.meetup_request_accepted
        MeetupRequest.STATUS_REJECTED -> R.string.meetup_request_rejected
        MeetupRequest.STATUS_CANCELLED -> R.string.meetup_request_status_cancelled
        else -> R.string.meetup_request_pending
    }
)

fun meetupStatusColors(context: Context, status: String): Pair<Int, Int> {
    val bg = when (status) {
        Meetup.STATUS_OPEN -> R.color.brand_teal_light
        Meetup.STATUS_FULL -> R.color.status_due_soon_bg
        Meetup.STATUS_CANCELLED -> R.color.status_overdue_bg
        else -> R.color.surface_variant
    }
    val fg = when (status) {
        Meetup.STATUS_OPEN -> R.color.brand_teal_dark
        Meetup.STATUS_FULL -> R.color.status_due_soon
        Meetup.STATUS_CANCELLED -> R.color.status_overdue
        else -> R.color.text_secondary
    }
    return context.getColor(bg) to context.getColor(fg)
}

fun meetupRequestStatusColors(context: Context, status: String): Pair<Int, Int> {
    val bg = when (status) {
        MeetupRequest.STATUS_PENDING -> R.color.status_due_soon_bg
        MeetupRequest.STATUS_ACCEPTED -> R.color.brand_teal_light
        MeetupRequest.STATUS_REJECTED -> R.color.status_overdue_bg
        else -> R.color.surface_variant
    }
    val fg = when (status) {
        MeetupRequest.STATUS_PENDING -> R.color.status_due_soon
        MeetupRequest.STATUS_ACCEPTED -> R.color.brand_teal_dark
        MeetupRequest.STATUS_REJECTED -> R.color.status_overdue
        else -> R.color.text_secondary
    }
    return context.getColor(bg) to context.getColor(fg)
}
