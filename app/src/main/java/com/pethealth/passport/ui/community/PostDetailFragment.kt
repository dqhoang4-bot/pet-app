package com.pethealth.passport.ui.community

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.entity.PostImage
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentPostDetailBinding
import com.pethealth.passport.ui.common.ImageStripAdapter
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.relativeTime
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class PostDetailFragment : Fragment() {

    private var _binding: FragmentPostDetailBinding? = null
    private val binding get() = _binding!!
    private val postId: Long by lazy { requireArguments().getLong("postId") }

    private val viewModel: PostDetailViewModel by viewModels {
        viewModelFactory { PostDetailViewModel(postId, container.communityRepository) }
    }

    private val imagesAdapter = ImageStripAdapter()
    private val adapter = CommentAdapter(
        onReply = { comment -> startReply(comment) },
        onLikeComment = { comment ->
            viewLifecycleOwner.lifecycleScope.launch {
                runCatching { viewModel.toggleCommentReaction(comment.id) }
            }
        },
        onOpenAuthor = { comment ->
            val authorId = comment.authorUserId ?: return@CommentAdapter
            if (authorId == container.settings.localUserId) {
                findNavController().navigate(R.id.profileFragment)
            } else {
                findNavController().navigate(
                    R.id.ownerProfileFragment,
                    bundleOf("ownerUserId" to authorId)
                )
            }
        }
    )
    private var currentPost: Post? = null
    private var replyParentId: Long? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPostDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerComments.adapter = adapter
        binding.recyclerImages.adapter = imagesAdapter

        binding.btnSend.setOnClickListener { sendComment() }
        binding.btnComment.setOnClickListener {
            binding.editComment.requestFocus()
        }
        binding.btnLike.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch { viewModel.toggleLike() }
        }
        binding.btnBookmark.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch { viewModel.toggleBookmark() }
        }
        binding.btnDelete.setOnClickListener { confirmDelete() }
        binding.btnCancelReply.setOnClickListener { clearReply() }
        binding.txtAuthor.setOnClickListener {
            val post = currentPost ?: return@setOnClickListener
            val authorId = post.authorUserId ?: return@setOnClickListener
            if (authorId == container.settings.localUserId) {
                findNavController().navigate(R.id.profileFragment)
            } else {
                findNavController().navigate(
                    R.id.ownerProfileFragment,
                    bundleOf("ownerUserId" to authorId)
                )
            }
        }

        collectFlow(viewModel.state) { state ->
            val post = state.post
            if (post == null) return@collectFlow
            currentPost = post
            bindPost(post, state)
            adapter.submitList(state.comments)
            adapter.submitReactions(state.commentReactionCounts, state.reactedCommentIds)
            binding.txtNoComments.visible(state.comments.isEmpty())
            binding.recyclerComments.visible(state.comments.isNotEmpty())
        }
    }

    private fun bindPost(post: Post, state: PostDetailUiState) {
        val context = requireContext()
        binding.txtAvatar.text = Species.emoji(post.speciesTag)
        binding.txtAuthor.text = post.authorName
        binding.txtMeta.text = listOf(
            post.petName,
            context.getString(Species.option(post.speciesTag).labelRes),
            relativeTime(context, post.createdAt)
        ).filter { it.isNotBlank() }.joinToString(" • ")
        binding.txtContent.text = post.content

        val uris = if (state.images.isNotEmpty()) {
            state.images.map { it.imageUri }
        } else {
            listOfNotNull(post.imageUri)
        }
        binding.recyclerImages.visible(uris.isNotEmpty())
        imagesAdapter.submitList(uris)

        binding.btnLike.text = context.getString(R.string.community_likes, post.likeCount)
        binding.btnComment.text = context.getString(R.string.community_comments, post.commentCount)
        binding.btnLike.setIconResource(
            if (post.likedByMe) R.drawable.ic_favorite else R.drawable.ic_favorite_border
        )
        binding.btnLike.iconTint = ColorStateList.valueOf(
            ContextCompat.getColor(
                context,
                if (post.likedByMe) R.color.brand_coral else R.color.text_secondary
            )
        )
        binding.btnBookmark.setImageResource(
            if (state.bookmarked) R.drawable.ic_bookmark else R.drawable.ic_bookmark_border
        )
        binding.btnBookmark.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                context,
                if (state.bookmarked) R.color.brand_teal else R.color.text_secondary
            )
        )
        val settings = container.settings
        val isOwner = post.authorUserId?.let { it == settings.localUserId }
            ?: (post.authorName == settings.ownerName)
        binding.btnDelete.visible(isOwner)
    }

    private fun startReply(comment: com.pethealth.passport.data.local.entity.Comment) {
        replyParentId = comment.id
        binding.txtReplying.text = getString(R.string.community_replying_to, comment.authorName)
        binding.containerReply.visible(true)
        binding.editComment.requestFocus()
    }

    private fun clearReply() {
        replyParentId = null
        binding.containerReply.visible(false)
    }

    private fun sendComment() {
        val content = binding.editComment.text?.toString()?.trim().orEmpty()
        if (content.isBlank()) return
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { viewModel.addComment(content, replyParentId) }
                .onSuccess {
                    binding.editComment.setText("")
                    clearReply()
                }
                .onFailure { toast(getString(R.string.feature_error_generic)) }
        }
    }

    private fun confirmDelete() {
        val post = currentPost ?: return
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.community_title)
            .setMessage(R.string.community_delete_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    runCatching { viewModel.deletePost(post) }
                        .onSuccess {
                            toast(getString(R.string.common_delete))
                            findNavController().navigateUp()
                        }
                        .onFailure { toast(getString(R.string.feature_error_generic)) }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
