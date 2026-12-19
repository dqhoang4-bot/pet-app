package com.pethealth.passport.ui.meetup

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.data.local.model.MeetupRequestWithPet
import com.pethealth.passport.databinding.ItemMeetupRequestBinding
import com.pethealth.passport.ui.common.meetupRequestStatusLabel
import com.pethealth.passport.ui.common.visible

class MeetupRequestAdapter(
    private val onAccept: (MeetupRequestWithPet) -> Unit,
    private val onReject: (MeetupRequestWithPet) -> Unit
) : ListAdapter<MeetupRequestWithPet, MeetupRequestAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemMeetupRequestBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemMeetupRequestBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val request = item.request
        val context = holder.binding.root.context
        with(holder.binding) {
            txtPetName.text = listOf(
                item.petName,
                speciesLabel(context, item.petSpecies)
            ).joinToString(" • ")
            txtMessage.text = request.message.ifBlank {
                context.getString(com.pethealth.passport.R.string.meetup_request_message_empty)
            }
            txtStatus.text = meetupRequestStatusLabel(context, request.status)
            val pending = request.status == com.pethealth.passport.data.local.entity.MeetupRequest.STATUS_PENDING
            btnAccept.visible(pending)
            btnReject.visible(pending)
            btnAccept.setOnClickListener { onAccept(item) }
            btnReject.setOnClickListener { onReject(item) }
        }
    }

    private fun speciesLabel(context: Context, key: String): String {
        val option = com.pethealth.passport.data.model.Species.option(key)
        return context.getString(option.labelRes)
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<MeetupRequestWithPet>() {
            override fun areItemsTheSame(a: MeetupRequestWithPet, b: MeetupRequestWithPet) =
                a.request.id == b.request.id

            override fun areContentsTheSame(a: MeetupRequestWithPet, b: MeetupRequestWithPet) =
                a == b
        }
    }
}
