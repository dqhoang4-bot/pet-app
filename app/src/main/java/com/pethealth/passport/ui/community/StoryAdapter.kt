package com.pethealth.passport.ui.community

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.ItemStoryBinding

class StoryAdapter(
    private val onClick: (PetStory) -> Unit
) : ListAdapter<PetStory, StoryAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemStoryBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemStoryBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val story = getItem(position)
        with(holder.binding) {
            txtAvatar.text = Species.emoji(story.species)
            txtName.text = story.petName.ifBlank { story.authorName }
            root.setOnClickListener { onClick(story) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<PetStory>() {
            override fun areItemsTheSame(a: PetStory, b: PetStory) = a.id == b.id
            override fun areContentsTheSame(a: PetStory, b: PetStory) = a == b
        }
    }
}
