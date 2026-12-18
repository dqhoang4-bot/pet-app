package com.pethealth.passport.ui.lostfound

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.util.Dates
import java.util.Calendar
import java.util.TimeZone

internal fun LostFoundReport.kindLabel(context: Context): String =
    context.getString(
        when (kind) {
            LostFoundReport.KIND_LOST -> R.string.lost_found_kind_lost
            LostFoundReport.KIND_FOUND -> R.string.lost_found_kind_found
            else -> R.string.lost_found_kind_unknown
        }
    )

internal fun LostFoundReport.statusLabel(context: Context): String =
    context.getString(
        when (status) {
            LostFoundReport.STATUS_ACTIVE -> R.string.lost_found_status_active
            LostFoundReport.STATUS_REUNITED -> R.string.lost_found_status_reunited
            LostFoundReport.STATUS_CLOSED -> R.string.lost_found_status_closed
            else -> R.string.lost_found_status_unknown
        }
    )

internal fun lostFoundStatusBackground(context: Context, status: String): Int =
    ContextCompat.getColor(
        context,
        when (status) {
            LostFoundReport.STATUS_ACTIVE -> R.color.status_due_soon_bg
            LostFoundReport.STATUS_REUNITED -> R.color.status_upcoming_bg
            else -> R.color.surface_variant
        }
    )

internal fun lostFoundStatusText(context: Context, status: String): Int =
    ContextCompat.getColor(
        context,
        when (status) {
            LostFoundReport.STATUS_ACTIVE -> R.color.status_due_soon
            LostFoundReport.STATUS_REUNITED -> R.color.status_upcoming
            else -> R.color.text_secondary
        }
    )

internal fun TextView.bindLostFoundStatus(label: String, status: String) {
    text = label
    background = GradientDrawable().apply {
        setColor(lostFoundStatusBackground(context, status))
        cornerRadius = resources.getDimension(R.dimen.space_s)
    }
    setTextColor(lostFoundStatusText(context, status))
}

internal fun Fragment.pickLostFoundDateTime(initialMillis: Long?, onPick: (Long) -> Unit) {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = initialMillis ?: System.currentTimeMillis()
    }
    val datePicker = MaterialDatePicker.Builder.datePicker()
        .setTitleText(R.string.lost_found_pick_date)
        .setSelection(initialMillis ?: System.currentTimeMillis())
        .build()
    datePicker.addOnPositiveButtonClickListener { utcMillis ->
        val localMillis = utcMillis + TimeZone.getDefault().getOffset(utcMillis)
        calendar.timeInMillis = localMillis
        val timePicker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(calendar.get(Calendar.HOUR_OF_DAY))
            .setMinute(calendar.get(Calendar.MINUTE))
            .setTitleText(R.string.lost_found_pick_time)
            .build()
        timePicker.addOnPositiveButtonClickListener {
            calendar.set(Calendar.HOUR_OF_DAY, timePicker.hour)
            calendar.set(Calendar.MINUTE, timePicker.minute)
            calendar.set(Calendar.SECOND, 0)
            calendar.set(Calendar.MILLISECOND, 0)
            onPick(calendar.timeInMillis)
        }
        timePicker.show(childFragmentManager, "lost_found_time_picker")
    }
    datePicker.show(childFragmentManager, "lost_found_date_picker")
}

internal fun formatLostFoundDateTime(millis: Long?): String =
    millis?.let { Dates.format(it, "dd/MM/yyyy HH:mm") }.orEmpty()
