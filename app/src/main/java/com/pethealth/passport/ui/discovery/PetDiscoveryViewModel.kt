package com.pethealth.passport.ui.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Follow
import com.pethealth.passport.data.local.entity.PetProfile
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.repository.CommunityRepository
import com.pethealth.passport.data.repository.FollowRepository
import com.pethealth.passport.data.repository.PetProfileRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class DiscoverySort {
    RECENT,
    MOST_FOLLOWED
}

data class PetProfileCard(
    val profile: PetProfile,
    val isFollowing: Boolean,
    val followerCount: Int = 0
)

data class PetDiscoveryUiState(
    val cards: List<PetProfileCard> = emptyList(),
    val speciesFilter: String? = null,
    val breedFilter: String? = null,
    val searchQuery: String = "",
    val sort: DiscoverySort = DiscoverySort.RECENT,
    val breeds: List<String> = emptyList()
)

class PetDiscoveryViewModel(
    profileRepository: PetProfileRepository,
    private val followRepository: FollowRepository
) : ViewModel() {

    private val speciesFilter = MutableStateFlow<String?>(null)
    private val breedFilter = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val sort = MutableStateFlow(DiscoverySort.RECENT)

    private val baseData = combine(
        profileRepository.profiles,
        followRepository.followedPetProfileIds(),
        followRepository.petFollowerCounts()
    ) { profiles, followedIds, counts ->
        Triple(profiles, followedIds, counts)
    }

    val state: StateFlow<PetDiscoveryUiState> = combine(
        baseData,
        combine(speciesFilter, breedFilter, searchQuery, sort) { species, breed, query, s ->
            DiscoveryFilters(species, breed, query, s)
        }
    ) { (profiles, followedIds, counts), filters ->
        val query = filters.query.trim()
        val filtered = profiles.filter { profile ->
            (filters.species == null || profile.species == filters.species) &&
                (filters.breed == null || profile.breed == filters.breed) &&
                (query.isEmpty() || profile.petName.contains(query, ignoreCase = true) ||
                    profile.ownerName.contains(query, ignoreCase = true) ||
                    profile.breed.contains(query, ignoreCase = true) ||
                    profile.species.contains(query, ignoreCase = true))
        }
        val sorted = when (filters.sort) {
            DiscoverySort.RECENT -> filtered.sortedByDescending { it.createdAt }
            DiscoverySort.MOST_FOLLOWED -> filtered.sortedWith(
                compareByDescending<PetProfile> { counts[it.id] ?: 0 }
                    .thenByDescending { it.createdAt }
            )
        }
        PetDiscoveryUiState(
            cards = sorted.map { profile ->
                PetProfileCard(
                    profile = profile,
                    isFollowing = profile.id in followedIds,
                    followerCount = counts[profile.id] ?: 0
                )
            },
            speciesFilter = filters.species,
            breedFilter = filters.breed,
            searchQuery = filters.query,
            sort = filters.sort,
            breeds = profiles.map { it.breed }.filter { it.isNotBlank() }.distinct().sorted()
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PetDiscoveryUiState()
    )

    private data class DiscoveryFilters(
        val species: String?,
        val breed: String?,
        val query: String,
        val sort: DiscoverySort
    )

    fun setSpeciesFilter(species: String?) {
        speciesFilter.value = species
    }

    fun setBreedFilter(breed: String?) {
        breedFilter.value = breed
    }

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setSort(sort: DiscoverySort) {
        this.sort.value = sort
    }

    suspend fun toggleFollow(card: PetProfileCard): Boolean =
        followRepository.togglePetFollow(card.profile.id, card.profile.ownerUserId)
}

data class PetProfileDetailUiState(
    val profile: PetProfile? = null,
    val isFollowing: Boolean = false,
    val followerCount: Int = 0,
    val activities: List<ProfileActivityItem> = emptyList()
)

data class ProfileActivityItem(
    val key: String,
    val isQuickStatus: Boolean,
    val content: String,
    val petName: String,
    val createdAt: Long,
    val postId: Long? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class PetProfileDetailViewModel(
    profileId: Long,
    profileRepository: PetProfileRepository,
    private val followRepository: FollowRepository,
    communityRepository: CommunityRepository
) : ViewModel() {

    private val profileFlow = profileRepository.profile(profileId)
    private val followerCountFlow = followRepository.petFollowerCount(profileId)

    val state: StateFlow<PetProfileDetailUiState> = combine(
        profileFlow,
        followRepository.followedPetProfileIds(),
        followerCountFlow,
        communityRepository.posts
    ) { profile, followedIds, followerCount, posts ->
        val ownerId = profile?.ownerUserId
        val activities = if (ownerId == null) {
            emptyList()
        } else {
            posts
                .filter { it.authorUserId == ownerId && it.visibility == Post.VISIBILITY_PUBLIC }
                .map { post ->
                    ProfileActivityItem(
                        key = "POST:${post.id}",
                        isQuickStatus = post.isQuickStatus,
                        content = post.content,
                        petName = post.petName,
                        createdAt = post.createdAt,
                        postId = post.id
                    )
                }
                .sortedByDescending { it.createdAt }
        }
        PetProfileDetailUiState(
            profile = profile,
            isFollowing = profileId in followedIds,
            followerCount = followerCount,
            activities = activities
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PetProfileDetailUiState()
    )

    suspend fun toggleFollow(profile: PetProfile): Boolean =
        followRepository.togglePetFollow(profile.id, profile.ownerUserId)
}

data class FollowingItem(
    val key: String,
    val type: String,
    val title: String,
    val subtitle: String,
    val ownerUserId: String,
    val profileId: Long? = null
)

data class FollowingUiState(
    val items: List<FollowingItem> = emptyList()
)

class FollowingViewModel(
    profileRepository: PetProfileRepository,
    private val followRepository: FollowRepository
) : ViewModel() {

    val state: StateFlow<FollowingUiState> = combine(
        followRepository.followingTargets(),
        profileRepository.profiles
    ) { follows, profiles ->
        val items = follows.mapNotNull { follow ->
            if (follow.targetType == Follow.TYPE_PET) {
                val profile = profiles.firstOrNull { it.id.toString() == follow.targetId }
                    ?: return@mapNotNull null
                FollowingItem(
                    key = "PET:${profile.id}",
                    type = Follow.TYPE_PET,
                    title = profile.petName,
                    subtitle = profile.ownerName,
                    ownerUserId = profile.ownerUserId,
                    profileId = profile.id
                )
            } else {
                val profile = profiles.firstOrNull { it.ownerUserId == follow.targetId }
                FollowingItem(
                    key = "OWNER:${follow.targetId}",
                    type = Follow.TYPE_OWNER,
                    title = profile?.ownerName ?: "Người dùng",
                    subtitle = profile?.petName.orEmpty(),
                    ownerUserId = follow.targetId,
                    profileId = profile?.id
                )
            }
        }
        FollowingUiState(items = items)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        FollowingUiState()
    )

    suspend fun unfollow(item: FollowingItem) {
        if (item.type == Follow.TYPE_PET && item.profileId != null) {
            followRepository.togglePetFollow(item.profileId, item.ownerUserId)
        } else {
            followRepository.toggleFollow(item.ownerUserId)
        }
    }
}

data class OwnerProfileUiState(
    val ownerUserId: String = "",
    val ownerName: String = "",
    val isFollowing: Boolean = false,
    val followerCount: Int = 0,
    val followingCount: Int = 0,
    val pets: List<PetProfileCard> = emptyList(),
    val activities: List<ProfileActivityItem> = emptyList()
)

class OwnerProfileViewModel(
    private val ownerUserId: String,
    profileRepository: PetProfileRepository,
    private val followRepository: FollowRepository,
    communityRepository: CommunityRepository,
    currentUserIdProvider: () -> String
) : ViewModel() {

    private val ownerProfiles = profileRepository.profiles.map { profiles ->
        profiles.filter { it.ownerUserId == ownerUserId }
    }

    private val followFlags = combine(
        followRepository.followedOwnerIds(),
        followRepository.followedPetProfileIds()
    ) { owners, pets -> owners to pets }

    private val counts = combine(
        followRepository.followerCount(ownerUserId),
        followRepository.followingCount(ownerUserId)
    ) { followers, following -> followers to following }

    private val contentData = combine(
        followRepository.petFollowerCounts(),
        communityRepository.posts
    ) { petCounts, posts -> petCounts to posts }

    val state: StateFlow<OwnerProfileUiState> = combine(
        ownerProfiles,
        followFlags,
        counts,
        contentData
    ) { profiles, (followedOwners, followedPets), (followerCount, followingCount), (petCounts, posts) ->
        OwnerProfileUiState(
            ownerUserId = ownerUserId,
            ownerName = profiles.firstOrNull()?.ownerName ?: "",
            isFollowing = ownerUserId in followedOwners,
            followerCount = followerCount,
            followingCount = followingCount,
            pets = profiles.map { profile ->
                PetProfileCard(profile, profile.id in followedPets, petCounts[profile.id] ?: 0)
            },
            activities = posts
                .filter {
                    it.authorUserId == ownerUserId &&
                        it.visibility == Post.VISIBILITY_PUBLIC
                }
                .map { post ->
                    ProfileActivityItem(
                        key = "POST:${post.id}",
                        isQuickStatus = post.isQuickStatus,
                        content = post.content,
                        petName = post.petName,
                        createdAt = post.createdAt,
                        postId = post.id
                    )
                }
                .sortedByDescending { it.createdAt }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        OwnerProfileUiState(ownerUserId = ownerUserId)
    )

    val isOwnProfile: Boolean = ownerUserId == currentUserIdProvider()

    suspend fun toggleFollow(): Boolean = followRepository.toggleFollow(ownerUserId)

    suspend fun togglePetFollow(card: PetProfileCard): Boolean =
        followRepository.togglePetFollow(card.profile.id, card.profile.ownerUserId)
}

data class FollowersUiState(
    val followers: List<FollowerItem> = emptyList()
)

data class FollowerItem(
    val userId: String,
    val displayName: String,
    val isFollowingBack: Boolean,
    val isSelf: Boolean
)

class FollowersViewModel(
    ownerUserId: String,
    profileRepository: PetProfileRepository,
    private val followRepository: FollowRepository,
    private val currentUserIdProvider: () -> String
) : ViewModel() {

    val state: StateFlow<FollowersUiState> = combine(
        followRepository.followersForOwner(ownerUserId),
        followRepository.followedOwnerIds(),
        profileRepository.profiles
    ) { followers, followed, profiles ->
        val selfId = currentUserIdProvider()
        FollowersUiState(
            followers = followers.map { follow ->
                val name = if (follow.followerUserId == selfId) {
                    "Bạn"
                } else {
                    profiles.firstOrNull { it.ownerUserId == follow.followerUserId }?.ownerName
                        ?: "Người dùng"
                }
                FollowerItem(
                    userId = follow.followerUserId,
                    displayName = name,
                    isFollowingBack = follow.followerUserId in followed,
                    isSelf = follow.followerUserId == selfId
                )
            }
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        FollowersUiState()
    )

    suspend fun toggleFollowBack(userId: String) {
        followRepository.toggleFollow(userId)
    }
}
