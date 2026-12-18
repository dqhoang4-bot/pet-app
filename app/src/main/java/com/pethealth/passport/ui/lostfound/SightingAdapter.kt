package com.pethealth.passport.ui.lostfound

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.databinding.ItemLostFoundSightingBinding
import com.pethealth.passport.ui.common.visible
import java.io.File

class SightingAdapter :
    ListAdapter<LostFoundSighting, SightingAdapter.ViewHolder>(DIFF) {

    inner class ViewHolder(val binding: ItemLostFoundSightingBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            ItemLostFoundSightingBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val sighting = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtReporter.text = sighting.reporterName
            txtWhen.text = sighting.sightedAt?.let {
                context.getString(R.string.lost_found_sighting_meta, sighting.location, formatLostFoundDateTime(it))
            } ?: sighting.location
            txtDescription.text = sighting.description
            txtContact.text = listOf(sighting.contactPhone, sighting.contactEmail)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
            txtContact.visible(txtContact.text.isNotBlank())

            val imageUri = sighting.imageUri
            imgPhoto.visible(!imageUri.isNullOrBlank())
            if (!imageUri.isNullOrBlank()) {
                val source: Any =
                    if (imageUri.startsWith("content://") || imageUri.startsWith("file://")) {
                        Uri.parse(imageUri)
                    } else {
                        File(imageUri)
                    }
                imgPhoto.load(source) {
                    crossfade(true)
                    placeholder(R.drawable.bg_image_placeholder)
                    error(R.drawable.bg_image_placeholder)
                }
            } else {
                imgPhoto.setImageDrawable(null)
            }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<LostFoundSighting>() {
            override fun areItemsTheSame(oldItem: LostFoundSighting, newItem: LostFoundSighting) =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: LostFoundSighting, newItem: LostFoundSighting) =
                oldItem == newItem
        }
    }
}
