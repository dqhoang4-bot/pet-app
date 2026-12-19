package com.pethealth.passport.ui.meetup

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.data.local.model.MeetupSummary
import com.pethealth.passport.databinding.ItemMeetupBinding
import com.pethealth.passport.ui.common.eventTypeLabel
import com.pethealth.passport.ui.common.meetupActivityLabel
import com.pethealth.passport.ui.common.meetupStatusColors
import com.pethealth.passport.ui.common.meetupStatusLabel
import com.pethealth.passport.ui.common.speciesLabel
import com.pethealth.passport.util.Dates

class MeetupAdapter(
    private val onOpen: (MeetupSummary) -> Unit
) : ListAdapter<MeetupSummary, MeetupAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemMeetupBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemMeetupBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val meetup = item.meetup
        val context = holder.binding.root.context
        val (bg, fg) = meetupStatusColors(context, meetup.status)
        with(holder.binding) {
            txtTitle.text = meetup.title
            txtStatus.text = meetupStatusLabel(context, meetup.status)
            txtStatus.backgroundTintList = ColorStateList.valueOf(bg)
            txtStatus.setTextColor(fg)
            txtMeta.text = listOf(
                eventTypeLabel(context, meetup.eventType),
                meetupActivityLabel(context, meetup.activity),
                item.hostPetName,
                item.hostSpecies.label(context)
            ).filter { it.isNotBlank() }.joinToString(" • ")
            txtPlace.text = meetup.placeName
            txtTime.text = Dates.format(meetup.startAt, "HH:mm dd/MM/yyyy")
            txtParticipants.text = context.getString(
                com.pethealth.passport.R.string.meetup_participants_unlimited,
                item.attendingCount
            )
            root.setOnClickListener { onOpen(item) }
        }
    }

    private fun String.label(context: android.content.Context): String {
        val species = com.pethealth.passport.data.model.Species.option(this)
        return context.getString(species.labelRes)
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<MeetupSummary>() {
            override fun areItemsTheSame(a: MeetupSummary, b: MeetupSummary) =
                a.meetup.id == b.meetup.id

            override fun areContentsTheSame(a: MeetupSummary, b: MeetupSummary) = a == b
        }
    }
}
