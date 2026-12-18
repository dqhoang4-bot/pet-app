package com.pethealth.passport.ui.adoption

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.databinding.ItemMyAdoptionApplicationBinding

class MyAdoptionApplicationAdapter :
    ListAdapter<AdoptionApplication, MyAdoptionApplicationAdapter.ViewHolder>(DIFF) {

    inner class ViewHolder(val binding: ItemMyAdoptionApplicationBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            ItemMyAdoptionApplicationBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val application = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtListing.text = context.getString(
                com.pethealth.passport.R.string.adoption_application_listing,
                application.listingId
            )
            txtMessage.text = application.message.ifBlank {
                context.getString(com.pethealth.passport.R.string.adoption_no_message)
            }
            txtStatus.bindAdoptionStatus(application.statusLabel(context), application.status)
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
