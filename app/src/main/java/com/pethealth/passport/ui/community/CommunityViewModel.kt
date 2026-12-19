package com.pethealth.passport.ui.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.PetStory
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.model.FeedEntry
import com.pethealth.passport.data.repository.CommunityRepository
import com.pethealth.passport.data.repository.FeedRepository
import com.pethealth.passport.data.repository.FollowRepository
import com.pethealth.passport.data.repository.StoryRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class CommunityUiState(
    val entries: List<FeedEntry> = emptyList(),
    val stories: List<PetStory> = emptyList(),
    val filterKey: String? = null,
    val cloudEnabled: Boolean = false,
    val refreshing: Boolean = false,
    val bookmarkedPostIds: Set<Long> = emptySet(),
    val followedPetNames: Set<String> = emptySet()
)

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityViewModel(
    private val feedRepository: FeedRepository,
    private val communityRepository: CommunityRepository,
    private val followRepository: FollowRepository,
    storyRepository: StoryRepository
) : ViewModel() {

    private val filter = MutableStateFlow<String?>(null)

    private val feed = filter.flatMapLatest { key ->
        feedRepository.observeFeed(typesForFilter(key))
    }

    private val followTargets = combine(
        followRepository.followedOwnerIds(),
        followRepository.followedPetNames()
    ) { owners, petNames -> owners to petNames }

    private val combined = combine(
        feed,
        filter,
        followTargets,
        communityRepository.cloudEnabled,
        communityRepository.refreshing
    ) { entries, key, targets, cloud, refreshing ->
        val (followedOwners, followedPetNames) = targets
        val visible = if (key == FILTER_FOLLOWING) {
            entries.filter { entry ->
                FollowFilter.matches(entry, followedOwners, followedPetNames)
            }
        } else {
            entries
        }
        CommunityUiState(
            entries = visible,
            filterKey = key,
            cloudEnabled = cloud,
            refreshing = refreshing,
            followedPetNames = followedPetNames
        )
    }

    val state: StateFlow<CommunityUiState> = combine(
        combined,
        communityRepository.bookmarkedPostIds,
        storyRepository.activeStories
    ) { ui, bookmarks, stories ->
        ui.copy(bookmarkedPostIds = bookmarks, stories = stories)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CommunityUiState()
    )

    fun setFilter(key: String?) {
        filter.value = key
    }

    fun refresh() = communityRepository.refresh()

    suspend fun toggleLike(postId: Long) = communityRepository.toggleLike(postId)

    suspend fun toggleBookmark(postId: Long) = communityRepository.toggleBookmark(postId)

    suspend fun deletePost(post: Post) = communityRepository.deletePost(post)

    private fun typesForFilter(key: String?): Set<String> = when (key) {
        FILTER_POST -> FeedRepository.GENERAL_TYPES
        FILTER_ADOPTION -> setOf(FeedItem.TYPE_ADOPTION)
        FILTER_LOST_FOUND -> setOf(FeedItem.TYPE_LOST, FeedItem.TYPE_FOUND)
        else -> FeedRepository.COMMUNITY_TYPES
    }

    companion object {
        const val FILTER_POST = "POST"
        const val FILTER_ADOPTION = "ADOPTION"
        const val FILTER_LOST_FOUND = "LOST_FOUND"
        const val FILTER_FOLLOWING = "FOLLOWING"
    }
}

object FollowFilter {
    fun matches(
        entry: FeedEntry,
        followedOwners: Set<String>,
        followedPetNames: Set<String>
    ): Boolean {
        val authorId = entry.authorId ?: return false
        if (authorId in followedOwners) return true
        val petName = entry.post?.petName
            ?: entry.adoption?.petName
            ?: entry.lostFound?.petName
        return !petName.isNullOrBlank() && petName in followedPetNames
    }
}
