package com.pethealth.passport.ui.profile

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.databinding.ItemProfilePostBinding
import com.pethealth.passport.ui.common.relativeTime

internal class ProfilePostAdapter(
    private val onClick: (Post) -> Unit
) : ListAdapter<Post, ProfilePostAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemProfilePostBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemProfilePostBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val post = getItem(position)
        with(holder.binding) {
            txtContent.text = post.content
            txtMeta.text = listOfNotNull(
                post.petName.takeIf { it.isNotBlank() },
                relativeTime(root.context, post.createdAt),
                if (post.visibility == Post.VISIBILITY_PRIVATE) {
                    root.context.getString(R.string.community_private)
                } else {
                    null
                }
            ).joinToString(" • ")
            root.setOnClickListener { onClick(post) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Post>() {
            override fun areItemsTheSame(a: Post, b: Post) = a.id == b.id
            override fun areContentsTheSame(a: Post, b: Post) = a == b
        }
    }
}
