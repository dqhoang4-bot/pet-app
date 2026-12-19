package com.pethealth.passport.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.repository.CommunityRepository
import com.pethealth.passport.data.repository.MeetupRepository
import com.pethealth.passport.data.repository.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class ProfileUiState(
    val ownerName: String = "",
    val userId: String = "",
    val myPosts: List<Post> = emptyList(),
    val bookmarkCount: Int = 0,
    val attendingMeetups: Int = 0
)

class ProfileViewModel(
    private val settings: SettingsRepository,
    communityRepository: CommunityRepository,
    meetupRepository: MeetupRepository
) : ViewModel() {

    val state: StateFlow<ProfileUiState> = combine(
        communityRepository.posts,
        communityRepository.bookmarkedPostIds,
        meetupRepository.userInterests()
    ) { posts, bookmarks, interests ->
        val userId = settings.localUserId
        val ownerName = settings.ownerName
        ProfileUiState(
            ownerName = ownerName,
            userId = userId,
            myPosts = posts.filter { post ->
                post.authorUserId?.let { it == userId } ?: (post.authorName == ownerName)
            }.sortedByDescending { it.createdAt },
            bookmarkCount = bookmarks.size,
            attendingMeetups = interests.count {
                it.status == MeetupInterest.STATUS_ATTENDING
            }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ProfileUiState(
            ownerName = settings.ownerName,
            userId = settings.localUserId
        )
    )
}
