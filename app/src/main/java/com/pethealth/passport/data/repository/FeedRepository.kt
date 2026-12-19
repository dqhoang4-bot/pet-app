package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.FeedDao
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.model.FeedEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class FeedRepository(
    private val feedDao: FeedDao,
    private val communityRepository: CommunityRepository,
    private val meetupRepository: MeetupRepository,
    private val adoptionRepository: AdoptionRepository,
    private val lostFoundRepository: LostFoundRepository,
    private val currentUserId: () -> String
) {
    companion object {
        val COMMUNITY_TYPES: Set<String> = setOf(
            FeedItem.TYPE_POST,
            FeedItem.TYPE_ADOPTION,
            FeedItem.TYPE_LOST,
            FeedItem.TYPE_FOUND
        )

        val GENERAL_TYPES: Set<String> = setOf(FeedItem.TYPE_POST)
    }

    fun observeFeed(types: Set<String>? = null): Flow<List<FeedEntry>> {
        val postData = combine(
            communityRepository.posts,
            communityRepository.allPostImages
        ) { posts, images -> posts to images }

        return combine(
            feedDao.observeAll(),
            postData,
            meetupRepository.meetups(),
            adoptionRepository.listings,
            lostFoundRepository.observeReports()
        ) { items, data, meetups, listings, reports ->
            val (posts, allImages) = data
            val postMap = posts.associateBy { it.id }
            val imagesByPost = allImages.groupBy { it.postId }
            val meetupMap = meetups.associateBy { it.id }
            val listingMap = listings.associateBy { it.id }
            val reportMap = reports.associateBy { it.id }
            val actorId = currentUserId()

            items.mapNotNull { item ->
                if (types != null && item.type !in types) return@mapNotNull null
                buildEntry(
                    item,
                    postMap,
                    imagesByPost,
                    meetupMap,
                    listingMap,
                    reportMap,
                    actorId
                )
            }.sortedWith(
                compareByDescending<FeedEntry> { it.createdAt }
                    .thenByDescending { it.sourceId }
            )
        }
    }

    private fun buildEntry(
        item: FeedItem,
        posts: Map<Long, Post>,
        imagesByPost: Map<Long, List<com.pethealth.passport.data.local.entity.PostImage>>,
        meetups: Map<Long, com.pethealth.passport.data.local.entity.Meetup>,
        listings: Map<Long, AdoptionListing>,
        reports: Map<Long, LostFoundReport>,
        actorId: String
    ): FeedEntry? {
        return when (item.type) {
            FeedItem.TYPE_POST -> {
                val post = posts[item.sourceId] ?: return null
                val visible = post.visibility == Post.VISIBILITY_PUBLIC ||
                    post.authorUserId == actorId
                if (!visible) return null
                FeedEntry(
                    type = item.type,
                    sourceId = item.sourceId,
                    createdAt = post.createdAt,
                    post = post,
                    postImages = imagesByPost[item.sourceId].orEmpty()
                )
            }
            FeedItem.TYPE_QUICK_STATUS -> {
                // Legacy index row from DB < 13; status content now lives in posts.
                val post = posts.values.firstOrNull { it.legacyStatusId == item.sourceId }
                    ?: return null
                FeedEntry(
                    type = FeedItem.TYPE_POST,
                    sourceId = post.id,
                    createdAt = post.createdAt,
                    post = post,
                    postImages = imagesByPost[post.id].orEmpty()
                )
            }
            FeedItem.TYPE_MEETUP -> {
                val meetup = meetups[item.sourceId] ?: return null
                FeedEntry(
                    type = item.type,
                    sourceId = item.sourceId,
                    createdAt = meetup.createdAt,
                    meetup = meetup
                )
            }
            FeedItem.TYPE_ADOPTION -> {
                val listing = listings[item.sourceId] ?: return null
                if (listing.status != AdoptionListing.STATUS_AVAILABLE) return null
                FeedEntry(
                    type = item.type,
                    sourceId = item.sourceId,
                    createdAt = listing.createdAt,
                    adoption = listing
                )
            }
            FeedItem.TYPE_LOST, FeedItem.TYPE_FOUND -> {
                val report = reports[item.sourceId] ?: return null
                if (report.status != LostFoundReport.STATUS_ACTIVE) return null
                FeedEntry(
                    type = item.type,
                    sourceId = item.sourceId,
                    createdAt = report.createdAt,
                    lostFound = report
                )
            }
            else -> null
        }
    }
}
