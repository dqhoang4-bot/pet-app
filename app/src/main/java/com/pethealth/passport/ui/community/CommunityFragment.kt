package com.pethealth.passport.ui.community

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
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
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.local.model.FeedEntry
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentCommunityBinding
import com.pethealth.passport.ui.common.ImageStripAdapter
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
                container.petRepository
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
            onDelete = { post -> confirmDelete(post) }
        )
    }

    private val selectedImagesAdapter = ImageStripAdapter { uri ->
        selectedImages.remove(uri)
        renderSelectedImages()
    }

    private val selectedImages = mutableListOf<String>()
    private var pets: List<Pet> = emptyList()
    private var petIds: List<Long> = emptyList()
    private var selectedPetId: Long? = null
    private var chipsReady = false

    private val pickImages = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        val remaining = (CommunityRepositoryLimits.MAX_POST_IMAGES - selectedImages.size).coerceAtLeast(0)
        uris.take(remaining).forEach { uri ->
            val value = uri.toString()
            if (value !in selectedImages) selectedImages.add(value)
        }
        if (uris.size > remaining && remaining < uris.size) {
            toast(getString(R.string.community_image_limit, CommunityRepositoryLimits.MAX_POST_IMAGES))
        }
        renderSelectedImages()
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
        binding.recyclerSelectedImages.adapter = selectedImagesAdapter
        binding.swipeRefresh.setOnRefreshListener { viewModel.refresh() }
        binding.btnPickImages.setOnClickListener { pickImages.launch("image/*") }
        binding.btnPublish.setOnClickListener { publish() }
        buildFilterChips()

        collectFlow(viewModel.state) { state ->
            pets = state.pets
            bindPets()
            adapter.submitList(state.entries)
            adapter.submitBookmarks(state.bookmarkedPostIds)
            binding.swipeRefresh.isRefreshing = state.refreshing
            binding.txtEmpty.visible(state.entries.isEmpty())
            binding.recyclerPosts.visible(state.entries.isNotEmpty())
            binding.txtStatus.text = getString(
                if (state.cloudEnabled) R.string.community_cloud else R.string.community_offline
            )
            binding.txtStatus.backgroundTintList = ContextCompat.getColorStateList(
                requireContext(),
                if (state.cloudEnabled) R.color.brand_teal_light else R.color.surface_variant
            )
        }
    }

    private fun buildFilterChips() {
        val options = listOf(
            null to R.string.community_all,
            FeedItem.TYPE_POST to R.string.feed_type_post,
            FeedItem.TYPE_ADOPTION to R.string.feed_type_adoption,
            FeedItem.TYPE_LOST to R.string.feed_type_lost,
            FeedItem.TYPE_FOUND to R.string.feed_type_found,
            FeedItem.TYPE_MEETUP to R.string.feed_type_meetup
        )
        options.forEachIndexed { index, (type, labelRes) ->
            val chip = Chip(requireContext()).apply {
                text = getString(labelRes)
                isCheckable = true
                isChecked = index == 0
                tag = type
                setOnClickListener { viewModel.setFilter(type) }
            }
            binding.chipSpecies.addView(chip)
        }
        chipsReady = true
    }

    private fun bindPets() {
        val labels = mutableListOf(getString(R.string.community_no_pet_attached))
        labels.addAll(pets.map { "${it.name} (${getString(Species.option(it.species).labelRes)})" })
        petIds = pets.map { it.id }
        binding.actvComposerPet.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        if (selectedPetId == null || selectedPetId !in petIds) {
            selectedPetId = null
            binding.actvComposerPet.setText(labels.first(), false)
        }
        binding.actvComposerPet.setOnItemClickListener { _, _, position, _ ->
            selectedPetId = if (position == 0) null else petIds.getOrNull(position - 1)
        }
    }

    private fun renderSelectedImages() {
        selectedImagesAdapter.submitList(selectedImages.toList())
        binding.recyclerSelectedImages.visible(selectedImages.isNotEmpty())
    }

    private fun publish() {
        val content = binding.editPostContent.text?.toString()?.trim().orEmpty()
        if (content.isBlank()) {
            toast(getString(R.string.community_content_required))
            return
        }
        val pet = pets.firstOrNull { it.id == selectedPetId }
        val visibility = if (binding.chkPrivate.isChecked) {
            Post.VISIBILITY_PRIVATE
        } else {
            Post.VISIBILITY_PUBLIC
        }
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                viewModel.createPost(
                    content = content,
                    speciesTag = pet?.species ?: "other",
                    petName = pet?.name.orEmpty(),
                    imageUris = selectedImages.toList(),
                    petId = pet?.id,
                    visibility = visibility
                )
            }.onSuccess {
                binding.editPostContent.setText("")
                binding.chkPrivate.isChecked = false
                selectedImages.clear()
                renderSelectedImages()
                toast(getString(R.string.community_posted))
            }.onFailure {
                toast(getString(R.string.community_publish_error))
            }
        }
    }

    private fun open(entry: FeedEntry) {
        when (entry.type) {
            FeedItem.TYPE_POST -> findNavController().navigate(
                R.id.postDetailFragment,
                bundleOf("postId" to entry.sourceId)
            )
            FeedItem.TYPE_MEETUP -> findNavController().navigate(
                R.id.meetupDetailFragment,
                bundleOf("meetupId" to entry.sourceId)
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

private object CommunityRepositoryLimits {
    const val MAX_POST_IMAGES = 10
}
