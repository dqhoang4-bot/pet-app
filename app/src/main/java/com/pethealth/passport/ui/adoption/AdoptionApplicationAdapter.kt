package com.pethealth.passport.ui.adoption

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.databinding.ItemAdoptionApplicationBinding
import com.pethealth.passport.ui.common.visible

class AdoptionApplicationAdapter(
    private val onAccept: (Long) -> Unit,
    private val onReject: (Long) -> Unit
) : ListAdapter<AdoptionApplication, AdoptionApplicationAdapter.ViewHolder>(DIFF) {

    inner class ViewHolder(val binding: ItemAdoptionApplicationBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            ItemAdoptionApplicationBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val application = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtApplicantName.text = application.applicantName
            txtContact.text = listOf(application.contactPhone, application.contactEmail)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            txtMessage.text = application.message.ifBlank {
                context.getString(com.pethealth.passport.R.string.adoption_no_message)
            }
            txtStatus.bindAdoptionStatus(application.statusLabel(context), application.status)

            val isPending = application.status == AdoptionApplication.STATUS_PENDING
            btnAccept.visible(isPending)
            btnReject.visible(isPending)
            btnAccept.setOnClickListener { onAccept(application.id) }
            btnReject.setOnClickListener { onReject(application.id) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<AdoptionApplication>() {
            override fun areItemsTheSame(
                oldItem: AdoptionApplication,
                newItem: AdoptionApplication
            ) = oldItem.id == newItem.id

            override fun areContentsTheSame(
                oldItem: AdoptionApplication,
                newItem: AdoptionApplication
            ) = oldItem == newItem
        }
    }
}
