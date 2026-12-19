package com.pethealth.passport.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.repository.CommunityRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class MyPostsViewModel(
    communityRepository: CommunityRepository
) : ViewModel() {
    val posts: StateFlow<List<Post>> = communityRepository.myPosts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )
}
