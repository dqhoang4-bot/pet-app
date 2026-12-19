package com.pethealth.passport.ui.discovery

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.databinding.FragmentFollowersBinding
import com.pethealth.passport.databinding.FragmentOwnerProfileBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class OwnerProfileFragment : Fragment() {

    private var _binding: FragmentOwnerProfileBinding? = null
    private val binding get() = _binding!!
    private val ownerUserId: String by lazy { requireArguments().getString("ownerUserId").orEmpty() }

    private val viewModel: OwnerProfileViewModel by viewModels {
        viewModelFactory {
            OwnerProfileViewModel(
                ownerUserId,
                container.petProfileRepository,
                container.followRepository,
                container.communityRepository
            ) { container.settings.localUserId }
        }
    }

    private val petsAdapter = createPetProfileAdapter(
        onOpen = { card ->
            findNavController().navigate(
                R.id.petProfileDetailFragment,
                bundleOf("profileId" to card.profile.id)
            )
        },
        onToggleFollow = { card ->
            viewLifecycleOwner.lifecycleScope.launch {
                runCatching { viewModel.togglePetFollow(card) }
                    .onFailure { toast(getString(R.string.feature_error_generic)) }
            }
        }
    )

    private val activityAdapter = ProfileActivityAdapter { item ->
        val postId = item.postId ?: return@ProfileActivityAdapter
        findNavController().navigate(R.id.postDetailFragment, bundleOf("postId" to postId))
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOwnerProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerPets.adapter = petsAdapter
        binding.recyclerActivities.adapter = activityAdapter
        collectFlow(viewModel.state) { state ->
            val context = requireContext()
            binding.txtOwnerName.text = state.ownerName.ifBlank {
                context.getString(R.string.owner_unknown)
            }
            binding.txtCounts.text = context.getString(
                R.string.owner_counts,
                state.followerCount,
                state.followingCount
            )
            binding.btnFollow.visible(!viewModel.isOwnProfile)
            binding.btnFollow.text = context.getString(
                if (state.isFollowing) R.string.follow_unfollow else R.string.follow_action
            )
            binding.btnFollow.setOnClickListener {
                viewLifecycleOwner.lifecycleScope.launch {
                    runCatching { viewModel.toggleFollow() }
                        .onFailure { toast(getString(R.string.feature_error_generic)) }
                }
            }
            binding.txtCounts.setOnClickListener {
                if (state.ownerUserId.isNotBlank()) {
                    findNavController().navigate(
                        R.id.followersFragment,
                        bundleOf("ownerUserId" to state.ownerUserId)
                    )
                }
            }
            petsAdapter.submitList(state.pets)
            binding.txtNoPets.visible(state.pets.isEmpty())
            activityAdapter.submitList(state.activities)
            binding.txtNoActivities.visible(state.activities.isEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class FollowersFragment : Fragment() {

    private var _binding: FragmentFollowersBinding? = null
    private val binding get() = _binding!!
    private val ownerUserId: String by lazy {
        arguments?.getString("ownerUserId") ?: container.settings.localUserId
    }

    private val viewModel: FollowersViewModel by viewModels {
        viewModelFactory {
            FollowersViewModel(
                ownerUserId,
                container.petProfileRepository,
                container.followRepository
            ) { container.settings.localUserId }
        }
    }

    private val adapter = FollowersAdapter { item ->
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { viewModel.toggleFollowBack(item.userId) }
                .onFailure { toast(getString(R.string.feature_error_generic)) }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFollowersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerFollowers.adapter = adapter
        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.followers)
            binding.txtEmpty.visible(state.followers.isEmpty())
            binding.recyclerFollowers.visible(state.followers.isNotEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
