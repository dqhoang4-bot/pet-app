package com.pethealth.passport.data.local.model

import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.PostImage

data class FeedEntry(
    val type: String,
    val sourceId: Long,
    val createdAt: Long,
    val post: Post? = null,
    val postImages: List<PostImage> = emptyList(),
    val meetup: Meetup? = null,
    val adoption: AdoptionListing? = null,
    val lostFound: LostFoundReport? = null
) {
    val key: String get() = "$type:$sourceId"

    val authorId: String?
        get() = post?.authorUserId
            ?: adoption?.creatorUserId
            ?: lostFound?.creatorUserId
}
