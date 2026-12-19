package com.pethealth.passport.ui.community

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.model.FeedEntry
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.ItemFeedBinding
import com.pethealth.passport.ui.common.ImageStripAdapter
import com.pethealth.passport.ui.common.loadLocalImage
import com.pethealth.passport.ui.common.meetupActivityLabel
import com.pethealth.passport.ui.common.relativeTime
import com.pethealth.passport.ui.common.visible
import com.pethealth.passport.util.Dates

class FeedAdapter(
    private val currentUserId: String,
    private val ownerName: String,
    private val onOpen: (FeedEntry) -> Unit,
    private val onLike: (Long) -> Unit,
    private val onComment: (Long) -> Unit,
    private val onBookmark: (Long) -> Unit,
    private val onDelete: (Post) -> Unit
) : ListAdapter<FeedEntry, FeedAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemFeedBinding) : RecyclerView.ViewHolder(binding.root) {
        val imagesAdapter = ImageStripAdapter()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val holder = VH(ItemFeedBinding.inflate(LayoutInflater.from(parent.context), parent, false))
        holder.binding.recyclerFeedImages.adapter = holder.imagesAdapter
        return holder
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val entry = getItem(position)
        val context = holder.binding.root.context
        val b = holder.binding
        b.recyclerFeedImages.visible(false)
        holder.imagesAdapter.submitList(emptyList())
        b.txtExtra.visible(false)
        b.btnLike.visible(false)
        b.btnComment.visible(false)
        b.btnBookmark.visible(false)
        b.btnDelete.visible(false)
        b.btnOpen.visible(false)
        b.txtPending.visible(false)
        b.btnOpen.setOnClickListener { onOpen(entry) }
        b.root.setOnClickListener { onOpen(entry) }

        val badge = when (entry.type) {
            FeedItem.TYPE_POST -> R.string.feed_type_post
            FeedItem.TYPE_MEETUP -> R.string.feed_type_meetup
            FeedItem.TYPE_ADOPTION -> R.string.feed_type_adoption
            FeedItem.TYPE_LOST -> R.string.feed_type_lost
            else -> R.string.feed_type_found
        }
        b.txtTypeBadge.setText(badge)

        when (entry.type) {
            FeedItem.TYPE_POST -> bindPost(holder, entry, entry.post ?: return)
            FeedItem.TYPE_MEETUP -> bindMeetup(holder, entry.meetup ?: return)
            FeedItem.TYPE_ADOPTION -> bindAdoption(holder, entry.adoption ?: return)
            FeedItem.TYPE_LOST, FeedItem.TYPE_FOUND -> bindLostFound(holder, entry.lostFound ?: return)
        }
    }

    private fun bindPost(holder: VH, entry: FeedEntry, post: Post) {
        val b = holder.binding
        val context = b.root.context
        b.txtAvatar.text = Species.emoji(post.speciesTag)
        b.txtAuthor.text = post.authorName
        b.txtMeta.text = listOf(
            post.petName,
            context.getString(Species.option(post.speciesTag).labelRes),
            relativeTime(context, post.createdAt)
        ).filter { it.isNotBlank() }.joinToString(" • ")
        b.txtContent.text = post.content
        b.txtPending.visible(post.pendingSync)

        val uris = if (entry.postImages.isNotEmpty()) {
            entry.postImages.map { it.imageUri }
        } else {
            listOfNotNull(post.imageUri)
        }
        bindImages(holder, uris)

        b.btnLike.visible(true).also {
            b.btnLike.text = context.getString(R.string.community_likes, post.likeCount)
            b.btnLike.setIconResource(
                if (post.likedByMe) R.drawable.ic_favorite else R.drawable.ic_favorite_border
            )
            b.btnLike.iconTint = ColorStateList.valueOf(
                ContextCompat.getColor(
                    context,
                    if (post.likedByMe) R.color.brand_coral else R.color.text_secondary
                )
            )
        }
        b.btnLike.setOnClickListener { onLike(post.id) }
        b.btnComment.visible(true).also {
            b.btnComment.text = context.getString(R.string.community_comments, post.commentCount)
        }
        b.btnComment.setOnClickListener { onComment(post.id) }
        b.btnBookmark.visible(true)
        val bookmarked = entryIsBookmarked(post.id)
        b.btnBookmark.setImageResource(
            if (bookmarked) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border
        )
        b.btnBookmark.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                context,
                if (bookmarked) R.color.brand_teal else R.color.text_secondary
            )
        )
        b.btnBookmark.setOnClickListener { onBookmark(post.id) }
        val isOwner = post.authorUserId?.let { it == currentUserId }
            ?: (post.authorName == ownerName)
        b.btnDelete.visible(isOwner)
        b.btnDelete.setOnClickListener { onDelete(post) }
    }

    private fun bindMeetup(holder: VH, meetup: Meetup) {
        val b = holder.binding
        val context = b.root.context
        b.txtAvatar.text = "🐾"
        b.txtAuthor.text = meetup.title
        b.txtMeta.text = listOf(
            context.getString(R.string.feed_type_meetup),
            meetupActivityLabel(context, meetup.activity),
            Dates.format(meetup.startAt, "HH:mm dd/MM/yyyy")
        ).joinToString(" • ")
        b.txtContent.text = meetup.description.ifBlank { meetup.placeName }
        b.txtExtra.visible(true)
        b.txtExtra.text = getStringSafe(context, R.string.meetup_place) + ": " + meetup.placeName
        b.btnOpen.visible(true)
        b.divider.visible(true)
    }

    private fun bindAdoption(holder: VH, listing: AdoptionListing) {
        val b = holder.binding
        val context = b.root.context
        b.txtAvatar.text = "🏠"
        b.txtAuthor.text = listing.title
        b.txtMeta.text = listOf(
            listing.creatorName,
            listing.petName,
            listing.species
        ).filter { it.isNotBlank() }.joinToString(" • ")
        b.txtContent.text = listing.description
        b.txtExtra.visible(true)
        b.txtExtra.text = context.getString(
            R.string.feed_status_prefix,
            context.getString(
                when (listing.status) {
                    AdoptionListing.STATUS_AVAILABLE -> R.string.adoption_status_available
                    AdoptionListing.STATUS_ADOPTED -> R.string.adoption_status_adopted
                    else -> R.string.adoption_status_closed
                }
            )
        )
        bindImages(holder, listOfNotNull(listing.imageUri))
        b.btnOpen.visible(true)
    }

    private fun bindLostFound(holder: VH, report: LostFoundReport) {
        val b = holder.binding
        val context = b.root.context
        b.txtAvatar.text = if (report.kind == LostFoundReport.KIND_LOST) "🔍" else "🎉"
        b.txtAuthor.text = listOf(
            context.getString(
                if (report.kind == LostFoundReport.KIND_LOST) {
                    R.string.lost_found_kind_lost
                } else {
                    R.string.lost_found_kind_found
                }
            ),
            report.petName
        ).filter { it.isNotBlank() }.joinToString(" • ")
        b.txtMeta.text = listOf(
            report.location,
            relativeTime(context, report.createdAt)
        ).filter { it.isNotBlank() }.joinToString(" • ")
        b.txtContent.text = report.description
        b.txtExtra.visible(true)
        b.txtExtra.text = context.getString(
            R.string.feed_status_prefix,
            context.getString(
                when (report.status) {
                    LostFoundReport.STATUS_ACTIVE -> R.string.lost_found_status_active
                    LostFoundReport.STATUS_REUNITED -> R.string.lost_found_status_reunited
                    else -> R.string.lost_found_status_closed
                }
            )
        )
        bindImages(holder, listOfNotNull(report.imageUri))
        b.btnOpen.visible(true)
    }

    private fun bindImages(holder: VH, uris: List<String>) {
        val clean = uris.filter { it.isNotBlank() }
        if (clean.isEmpty()) {
            holder.binding.recyclerFeedImages.visible(false)
            holder.imagesAdapter.submitList(emptyList())
        } else {
            holder.binding.recyclerFeedImages.visible(true)
            holder.imagesAdapter.submitList(clean)
        }
    }

    private fun entryIsBookmarked(postId: Long): Boolean = bookmarkedIds.contains(postId)

    private var bookmarkedIds: Set<Long> = emptySet()

    fun submitBookmarks(ids: Set<Long>) {
        bookmarkedIds = ids
        notifyItemRangeChanged(0, itemCount)
    }

    private fun getStringSafe(context: android.content.Context, res: Int): String =
        context.getString(res)

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<FeedEntry>() {
            override fun areItemsTheSame(a: FeedEntry, b: FeedEntry) = a.key == b.key
            override fun areContentsTheSame(a: FeedEntry, b: FeedEntry) = a == b
        }
    }
}
