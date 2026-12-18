package com.pethealth.passport.ui.lostfound

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.ItemLostFoundReportBinding
import com.pethealth.passport.ui.common.visible
import java.io.File

class LostFoundReportAdapter(
    private val onClick: (LostFoundReport) -> Unit
) : ListAdapter<LostFoundReport, LostFoundReportAdapter.ViewHolder>(DIFF) {

    inner class ViewHolder(val binding: ItemLostFoundReportBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
        ViewHolder(
            ItemLostFoundReportBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
        )

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val report = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtTitle.text = report.petName.ifBlank {
                context.getString(R.string.lost_found_unknown_pet)
            }
            txtKind.text = report.kindLabel(context)
            txtStatus.bindLostFoundStatus(report.statusLabel(context), report.status)
            txtMeta.text = context.getString(
                R.string.lost_found_report_meta,
                context.getString(Species.option(report.species).labelRes),
                report.location
            )
            txtDescription.text = report.description
            txtEmoji.text = Species.emoji(report.species)

            val imageUri = report.imageUri
            imgPhoto.visible(!imageUri.isNullOrBlank())
            txtEmoji.visible(imageUri.isNullOrBlank())
            if (!imageUri.isNullOrBlank()) {
                imgPhoto.load(File(imageUri.removePrefix("file://"))) {
                    crossfade(true)
                    placeholder(R.drawable.bg_image_placeholder)
                    error(R.drawable.bg_image_placeholder)
                }
            } else {
                imgPhoto.setImageDrawable(null)
            }
            root.setOnClickListener { onClick(report) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<LostFoundReport>() {
            override fun areItemsTheSame(oldItem: LostFoundReport, newItem: LostFoundReport) =
                oldItem.id == newItem.id

            override fun areContentsTheSame(oldItem: LostFoundReport, newItem: LostFoundReport) =
                oldItem == newItem
        }
    }
}
