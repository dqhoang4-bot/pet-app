package com.pethealth.passport.ui.discovery

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.R
import com.pethealth.passport.databinding.ItemFollowerBinding
import com.pethealth.passport.databinding.ItemFollowingBinding
import com.pethealth.passport.databinding.ItemProfilePostBinding
import com.pethealth.passport.ui.common.relativeTime

internal class ProfileActivityAdapter(
    private val onClick: (ProfileActivityItem) -> Unit
) : ListAdapter<ProfileActivityItem, ProfileActivityAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemProfilePostBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemProfilePostBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtContent.text = item.content
            txtMeta.text = listOf(
                context.getString(
                    if (item.isQuickStatus) R.string.feed_type_quick_status
                    else R.string.feed_type_post
                ),
                item.petName,
                relativeTime(context, item.createdAt)
            ).filter { it.isNotBlank() }.joinToString(" • ")
            root.setOnClickListener { onClick(item) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<ProfileActivityItem>() {
            override fun areItemsTheSame(a: ProfileActivityItem, b: ProfileActivityItem) =
                a.key == b.key

            override fun areContentsTheSame(a: ProfileActivityItem, b: ProfileActivityItem) = a == b
        }
    }
}

internal class FollowingAdapter(
    private val onClick: (FollowingItem) -> Unit,
    private val onUnfollow: (FollowingItem) -> Unit
) : ListAdapter<FollowingItem, FollowingAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemFollowingBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemFollowingBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtTitle.text = item.title
            txtSubtitle.text = item.subtitle
            txtType.text = context.getString(
                if (item.type == "PET") R.string.following_type_pet
                else R.string.following_type_owner
            )
            btnUnfollow.setOnClickListener { onUnfollow(item) }
            root.setOnClickListener { onClick(item) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<FollowingItem>() {
            override fun areItemsTheSame(a: FollowingItem, b: FollowingItem) = a.key == b.key
            override fun areContentsTheSame(a: FollowingItem, b: FollowingItem) = a == b
        }
    }
}

internal class FollowersAdapter(
    private val onToggleFollow: (FollowerItem) -> Unit
) : ListAdapter<FollowerItem, FollowersAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemFollowerBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemFollowerBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        val context = holder.binding.root.context
        with(holder.binding) {
            txtAvatar.text = if (item.isSelf) "👤" else "🐾"
            txtName.text = item.displayName
            btnFollow.visibility = if (item.isSelf) android.view.View.GONE else android.view.View.VISIBLE
            btnFollow.text = context.getString(
                if (item.isFollowingBack) R.string.follow_unfollow else R.string.follow_action
            )
            btnFollow.setOnClickListener { onToggleFollow(item) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<FollowerItem>() {
            override fun areItemsTheSame(a: FollowerItem, b: FollowerItem) = a.userId == b.userId
            override fun areContentsTheSame(a: FollowerItem, b: FollowerItem) = a == b
        }
    }
}
