package com.pethealth.passport.ui.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.model.FeedEntry
import com.pethealth.passport.data.repository.CommunityRepository
import com.pethealth.passport.data.repository.FeedRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class CommunityUiState(
    val entries: List<FeedEntry> = emptyList(),
    val pets: List<Pet> = emptyList(),
    val filter: String? = null,
    val cloudEnabled: Boolean = false,
    val refreshing: Boolean = false,
    val bookmarkedPostIds: Set<Long> = emptySet()
)

@OptIn(ExperimentalCoroutinesApi::class)
class CommunityViewModel(
    private val feedRepository: FeedRepository,
    private val communityRepository: CommunityRepository,
    petRepository: PetRepository
) : ViewModel() {

    private val filter = MutableStateFlow<String?>(null)

    private val feed = filter.flatMapLatest { selected ->
        feedRepository.observeFeed(selected?.let { setOf(it) })
    }

    val state: StateFlow<CommunityUiState> = combine(
        feed,
        petRepository.pets,
        filter,
        communityRepository.cloudEnabled,
        communityRepository.refreshing
    ) { entries, pets, selected, cloud, refreshing ->
        CommunityUiState(
            entries = entries,
            pets = pets,
            filter = selected,
            cloudEnabled = cloud,
            refreshing = refreshing
        )
    }.combine(communityRepository.bookmarkedPostIds) { ui, bookmarks ->
        ui.copy(bookmarkedPostIds = bookmarks)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        CommunityUiState()
    )

    fun setFilter(type: String?) {
        filter.value = type
    }

    fun refresh() = communityRepository.refresh()

    suspend fun toggleLike(postId: Long) = communityRepository.toggleLike(postId)

    suspend fun toggleBookmark(postId: Long) = communityRepository.toggleBookmark(postId)

    suspend fun deletePost(post: Post) = communityRepository.deletePost(post)

    suspend fun createPost(
        content: String,
        speciesTag: String,
        petName: String,
        imageUris: List<String>,
        petId: Long?,
        visibility: String
    ): Long = communityRepository.createPost(
        content = content,
        speciesTag = speciesTag,
        petName = petName,
        imageUris = imageUris,
        petId = petId,
        visibility = visibility
    )
}
