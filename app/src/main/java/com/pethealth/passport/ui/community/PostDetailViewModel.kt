package com.pethealth.passport.ui.community

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Comment
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.PostImage
import com.pethealth.passport.data.repository.CommunityRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class PostDetailUiState(
    val post: Post? = null,
    val images: List<PostImage> = emptyList(),
    val comments: List<Comment> = emptyList(),
    val bookmarked: Boolean = false,
    val currentUserId: String = "",
    val ownerName: String = ""
)

class PostDetailViewModel(
    private val postId: Long,
    private val communityRepository: CommunityRepository
) : ViewModel() {

    val state: StateFlow<PostDetailUiState> = combine(
        communityRepository.post(postId),
        communityRepository.postImages(postId),
        communityRepository.comments(postId),
        communityRepository.bookmarkedPostIds
    ) { post, images, comments, bookmarks ->
        PostDetailUiState(
            post = post,
            images = images,
            comments = flattenReplies(comments),
            bookmarked = postId in bookmarks
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PostDetailUiState()
    )

    suspend fun toggleLike() = communityRepository.toggleReaction(
        com.pethealth.passport.data.local.entity.Reaction.TARGET_POST,
        postId
    )

    suspend fun toggleBookmark(): Boolean = communityRepository.toggleBookmark(postId)

    suspend fun addComment(content: String, parentId: Long? = null): Long =
        communityRepository.addComment(postId, content, parentId)

    suspend fun deletePost(post: Post) = communityRepository.deletePost(post)

    private fun flattenReplies(comments: List<Comment>): List<Comment> {
        val topLevel = comments.filter { it.parentId == null }
            .sortedBy { it.createdAt }
        val repliesByParent = comments.filter { it.parentId != null }
            .groupBy { it.parentId!! }
        val result = mutableListOf<Comment>()
        topLevel.forEach { top ->
            result.add(top)
            result.addAll(repliesByParent[top.id].orEmpty().sortedBy { it.createdAt })
        }
        comments.filter { it.parentId != null && topLevel.none { top -> top.id == it.parentId } }
            .forEach { result.add(it) }
        return result
    }
}
