package com.pethealth.passport.ui.common

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.databinding.ItemImageStripBinding

class ImageStripAdapter(
    private val onRemove: ((String) -> Unit)? = null
) : ListAdapter<String, ImageStripAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemImageStripBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemImageStripBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val uri = getItem(position)
        holder.binding.imgStrip.loadLocalImage(uri)
        holder.binding.imgStrip.setOnClickListener { onRemove?.invoke(uri) }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<String>() {
            override fun areItemsTheSame(a: String, b: String) = a == b
            override fun areContentsTheSame(a: String, b: String) = a == b
        }
    }
}
