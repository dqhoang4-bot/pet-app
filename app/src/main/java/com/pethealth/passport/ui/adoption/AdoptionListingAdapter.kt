package com.pethealth.passport.ui.adoption

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.ItemAdoptionListingBinding
import com.pethealth.passport.ui.common.visible
import java.io.File

class AdoptionListingAdapter(
    private val onClick: (AdoptionListing) -> Unit
) : ListAdapter<AdoptionListing, AdoptionListingAdapter.ViewHolder>(DIFF) {

    inner class ViewHolder(val binding: ItemAdoptionListingBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            ItemAdoptionListingBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val listing = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtTitle.text = listing.title
            txtPetName.text = listing.petName
            txtMeta.text = context.getString(
                com.pethealth.passport.R.string.adoption_listing_meta,
                context.getString(Species.option(listing.species).labelRes),
                listing.breed.ifBlank { context.getString(com.pethealth.passport.R.string.adoption_breed_unknown) },
                listing.creatorName
            )
            txtStatus.bindAdoptionStatus(listing.statusLabel(context), listing.status)
            txtEmoji.text = Species.emoji(listing.species)

            val imageUri = listing.imageUri
            imgPhoto.visible(!imageUri.isNullOrBlank())
            txtEmoji.visible(imageUri.isNullOrBlank())
            if (!imageUri.isNullOrBlank()) {
                imgPhoto.load(File(imageUri.removePrefix("file://"))) {
                    crossfade(true)
                    placeholder(com.pethealth.passport.R.drawable.bg_image_placeholder)
                    error(com.pethealth.passport.R.drawable.bg_image_placeholder)
                }
            } else {
                imgPhoto.setImageDrawable(null)
            }
            root.setOnClickListener { onClick(listing) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<AdoptionListing>() {
            override fun areItemsTheSame(oldItem: AdoptionListing, newItem: AdoptionListing) =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: AdoptionListing, newItem: AdoptionListing) =
                oldItem == newItem
        }
    }
}
