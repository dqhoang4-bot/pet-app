package com.pethealth.passport.ui.community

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
import com.google.android.material.chip.Chip
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.FeedItem
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.model.FeedEntry
import com.pethealth.passport.databinding.FragmentCommunityBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class CommunityFragment : Fragment() {

    private var _binding: FragmentCommunityBinding? = null
    private val binding get() = _binding!!

    private val viewModel: CommunityViewModel by viewModels {
        viewModelFactory {
            CommunityViewModel(
                container.feedRepository,
                container.communityRepository,
                container.followRepository,
                container.storyRepository
            )
        }
    }

    private val adapter by lazy {
        FeedAdapter(
            currentUserId = container.settings.localUserId,
            ownerName = container.settings.ownerName,
            onOpen = { entry -> open(entry) },
            onLike = { postId ->
                viewLifecycleOwner.lifecycleScope.launch { viewModel.toggleLike(postId) }
            },
            onComment = { postId ->
                findNavController().navigate(
                    R.id.postDetailFragment,
                    bundleOf("postId" to postId)
                )
            },
            onBookmark = { postId ->
                viewLifecycleOwner.lifecycleScope.launch { viewModel.toggleBookmark(postId) }
            },
            onDelete = { post -> confirmDelete(post) },
            onOpenAuthor = { entry -> openAuthor(entry) },
            onOpenPet = { post -> openPetProfile(post) }
        )
    }

    private val storyAdapter = StoryAdapter { story ->
        StoryViewerDialogFragment.newInstance(story.id)
            .show(childFragmentManager, StoryViewerDialogFragment.TAG)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCommunityBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerPosts.adapter = adapter
        binding.recyclerStories.adapter = storyAdapter
        binding.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        binding.fabCreate.setOnClickListener { showComposerSheet() }
        binding.btnAddStory.setOnClickListener {
            StoryComposerSheet().show(childFragmentManager, "story_composer")
        }
        buildFilterChips()

        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.entries)
            adapter.submitBookmarks(state.bookmarkedPostIds)
            storyAdapter.submitList(state.stories)
            binding.swipeRefresh.isRefreshing = state.refreshing
            binding.txtEmpty.visible(state.entries.isEmpty())
            binding.recyclerPosts.visible(state.entries.isNotEmpty())
            if (state.entries.isEmpty() && state.filterKey == CommunityViewModel.FILTER_FOLLOWING) {
                binding.txtEmpty.setText(R.string.following_feed_empty)
                binding.txtEmpty.setOnClickListener {
                    findNavController().navigate(R.id.petDiscoveryFragment)
                }
            } else {
                binding.txtEmpty.setText(R.string.community_empty)
                binding.txtEmpty.setOnClickListener(null)
            }
            binding.txtStatus.text = getString(
                if (state.cloudEnabled) R.string.community_cloud else R.string.community_offline
            )
            binding.txtStatus.backgroundTintList = ContextCompat.getColorStateList(
                requireContext(),
                if (state.cloudEnabled) R.color.brand_teal_light else R.color.surface_variant
            )
        }
    }

    private fun showComposerSheet() {
        val sheet = CommunityComposerBottomSheet().apply {
            onAction = { action -> handleComposerAction(action) }
        }
        sheet.show(childFragmentManager, CommunityComposerBottomSheet.TAG)
    }

    private fun handleComposerAction(action: String) {
        when (action) {
            CommunityComposerBottomSheet.ACTION_POST -> {
                findNavController().navigate(R.id.createPostFragment)
            }
            CommunityComposerBottomSheet.ACTION_ADOPTION -> {
                findNavController().navigate(
                    R.id.adoptionEditFragment,
                    bundleOf("listingId" to 0L)
                )
            }
            CommunityComposerBottomSheet.ACTION_LOST -> {
                findNavController().navigate(
                    R.id.lostFoundEditFragment,
                    bundleOf(
                        "reportId" to 0L,
                        "initialKind" to LostFoundReport.KIND_LOST
                    )
                )
            }
            CommunityComposerBottomSheet.ACTION_FOUND -> {
                findNavController().navigate(
                    R.id.lostFoundEditFragment,
                    bundleOf(
                        "reportId" to 0L,
                        "initialKind" to LostFoundReport.KIND_FOUND
                    )
                )
            }
            CommunityComposerBottomSheet.ACTION_QUICK_STATUS -> {
                QuickStatusSheet().show(childFragmentManager, "quick_status_sheet")
            }
        }
    }

    private fun buildFilterChips() {
        val options = listOf(
            null to R.string.community_all,
            CommunityViewModel.FILTER_POST to R.string.feed_type_post,
            CommunityViewModel.FILTER_ADOPTION to R.string.feed_type_adoption,
            CommunityViewModel.FILTER_LOST_FOUND to R.string.community_filter_lost_found,
            CommunityViewModel.FILTER_FOLLOWING to R.string.community_filter_following
        )
        options.forEachIndexed { index, (key, labelRes) ->
            val chip = Chip(requireContext()).apply {
                text = getString(labelRes)
                isCheckable = true
                isChecked = index == 0
                tag = key
                setOnClickListener { viewModel.setFilter(key) }
            }
            binding.chipSpecies.addView(chip)
        }
    }

    private fun open(entry: FeedEntry) {
        when (entry.type) {
            FeedItem.TYPE_POST -> findNavController().navigate(
                R.id.postDetailFragment,
                bundleOf("postId" to entry.sourceId)
            )
            FeedItem.TYPE_ADOPTION -> findNavController().navigate(
                R.id.adoptionDetailFragment,
                bundleOf("listingId" to entry.sourceId)
            )
            FeedItem.TYPE_LOST, FeedItem.TYPE_FOUND -> findNavController().navigate(
                R.id.lostFoundDetailFragment,
                bundleOf("reportId" to entry.sourceId)
            )
        }
    }

    private fun openAuthor(entry: FeedEntry) {
        val authorId = entry.authorId ?: return
        if (authorId == container.settings.localUserId) {
            findNavController().navigate(R.id.profileFragment)
        } else {
            findNavController().navigate(
                R.id.ownerProfileFragment,
                bundleOf("ownerUserId" to authorId)
            )
        }
    }

    private fun openPetProfile(post: Post) {
        if (post.petName.isBlank()) return
        val authorId = post.authorUserId ?: return
        viewLifecycleOwner.lifecycleScope.launch {
            val profile = container.petProfileRepository.findProfile(
                authorId,
                post.petName
            ) ?: container.petProfileRepository.findProfileByOwner(authorId)
            if (profile != null) {
                findNavController().navigate(
                    R.id.petProfileDetailFragment,
                    bundleOf("profileId" to profile.id)
                )
            } else {
                toast(getString(R.string.profile_not_found))
            }
        }
    }

    private fun confirmDelete(post: Post) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.community_title)
            .setMessage(R.string.community_delete_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    runCatching { viewModel.deletePost(post) }
                        .onSuccess { toast(getString(R.string.common_delete)) }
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
