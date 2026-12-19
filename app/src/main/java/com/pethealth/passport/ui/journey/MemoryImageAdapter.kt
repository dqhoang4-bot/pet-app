package com.pethealth.passport.ui.journey

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.databinding.ItemMemoryImageBinding
import com.pethealth.passport.ui.common.loadLocalImage

class MemoryImageAdapter(
    private val onRemove: (String) -> Unit
) : ListAdapter<String, MemoryImageAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemMemoryImageBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemMemoryImageBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val uri = getItem(position)
        with(holder.binding) {
            imgMemoryPhoto.loadLocalImage(uri)
            btnRemove.setOnClickListener { onRemove(uri) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<String>() {
            override fun areItemsTheSame(a: String, b: String) = a == b
            override fun areContentsTheSame(a: String, b: String) = a == b
        }
    }
}
