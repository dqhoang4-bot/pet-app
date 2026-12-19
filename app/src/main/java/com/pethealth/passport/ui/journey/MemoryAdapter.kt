package com.pethealth.passport.ui.journey

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.data.local.model.PetMemoryWithImages
import com.pethealth.passport.databinding.ItemMemoryBinding
import com.pethealth.passport.ui.common.loadLocalImage
import com.pethealth.passport.ui.common.memoryCategoryLabel
import com.pethealth.passport.ui.common.visible
import com.pethealth.passport.util.Dates

class MemoryAdapter(
    private val onEdit: (PetMemoryWithImages) -> Unit,
    private val onShare: (PetMemoryWithImages) -> Unit,
    private val onDelete: (PetMemoryWithImages) -> Unit
) : ListAdapter<PetMemoryWithImages, MemoryAdapter.VH>(DIFF) {

    var currentUserId: String = ""
        set(value) {
            if (field != value) {
                field = value
                notifyDataSetChanged()
            }
        }

    inner class VH(val binding: ItemMemoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemMemoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val memory = item.memory
        val context = holder.binding.root.context
        with(holder.binding) {
            txtTitle.text = memory.title
            txtMeta.text = listOf(
                Dates.format(memory.occurredAt),
                memoryCategoryLabel(context, memory.category)
            ).joinToString(" • ")
            txtDescription.text = memory.description
            txtDescription.visible(memory.description.isNotBlank())
            txtShared.visible(memory.linkedPostId != null)

            val cover = item.images.firstOrNull()
            imgCover.visible(cover != null)
            if (cover != null) {
                imgCover.loadLocalImage(cover.imageUri)
            }

            val isOwner = memory.ownerId == currentUserId
            btnEdit.visible(isOwner)
            btnDelete.visible(isOwner)
            btnShare.visible(isOwner && memory.linkedPostId == null)
            root.isClickable = isOwner

            root.setOnClickListener { if (isOwner) onEdit(item) }
            btnEdit.setOnClickListener { onEdit(item) }
            btnShare.setOnClickListener { onShare(item) }
            btnDelete.setOnClickListener { onDelete(item) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<PetMemoryWithImages>() {
            override fun areItemsTheSame(a: PetMemoryWithImages, b: PetMemoryWithImages) =
                a.memory.id == b.memory.id

            override fun areContentsTheSame(a: PetMemoryWithImages, b: PetMemoryWithImages) =
                a == b
        }
    }
}
