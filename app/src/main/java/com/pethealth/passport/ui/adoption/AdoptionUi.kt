package com.pethealth.passport.ui.adoption

import android.content.Context
import android.graphics.drawable.GradientDrawable
import androidx.core.content.ContextCompat
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import android.widget.TextView

internal fun AdoptionListing.statusLabel(context: Context): String =
    context.getString(
        when (status) {
            AdoptionListing.STATUS_AVAILABLE -> R.string.adoption_status_available
            AdoptionListing.STATUS_PENDING -> R.string.adoption_status_pending
            AdoptionListing.STATUS_ADOPTED -> R.string.adoption_status_adopted
            AdoptionListing.STATUS_CLOSED -> R.string.adoption_status_closed
            else -> R.string.adoption_status_unknown
        }
    )

internal fun AdoptionApplication.statusLabel(context: Context): String =
    context.getString(
        when (status) {
            AdoptionApplication.STATUS_PENDING -> R.string.adoption_application_pending
            AdoptionApplication.STATUS_ACCEPTED -> R.string.adoption_application_accepted
            AdoptionApplication.STATUS_REJECTED -> R.string.adoption_application_rejected
            AdoptionApplication.STATUS_CANCELLED -> R.string.adoption_application_cancelled
            else -> R.string.adoption_status_unknown
        }
    )

internal fun statusBackgroundColor(context: Context, status: String): Int =
    ContextCompat.getColor(
        context,
        when (status) {
            AdoptionListing.STATUS_AVAILABLE, AdoptionApplication.STATUS_ACCEPTED ->
                R.color.status_upcoming_bg
            AdoptionListing.STATUS_PENDING, AdoptionApplication.STATUS_PENDING ->
                R.color.status_due_soon_bg
            AdoptionListing.STATUS_ADOPTED, AdoptionApplication.STATUS_REJECTED ->
                R.color.brand_coral_soft
            else -> R.color.surface_variant
        }
    )

internal fun statusTextColor(context: Context, status: String): Int =
    ContextCompat.getColor(
        context,
        when (status) {
            AdoptionListing.STATUS_AVAILABLE, AdoptionApplication.STATUS_ACCEPTED ->
                R.color.status_upcoming
            AdoptionListing.STATUS_PENDING, AdoptionApplication.STATUS_PENDING ->
                R.color.status_due_soon
            AdoptionListing.STATUS_ADOPTED, AdoptionApplication.STATUS_REJECTED ->
                R.color.brand_coral
            else -> R.color.text_secondary
        }
    )

internal fun TextView.bindAdoptionStatus(label: String, status: String) {
    text = label
    background = GradientDrawable().apply {
        setColor(statusBackgroundColor(context, status))
        cornerRadius = resources.getDimension(R.dimen.space_s)
    }
    setTextColor(statusTextColor(context, status))
}
