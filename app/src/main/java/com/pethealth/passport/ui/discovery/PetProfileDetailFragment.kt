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
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentPetProfileDetailBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.loadLocalImage
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class PetProfileDetailFragment : Fragment() {

    private var _binding: FragmentPetProfileDetailBinding? = null
    private val binding get() = _binding!!
    private val profileId: Long by lazy { requireArguments().getLong("profileId") }

    private val viewModel: PetProfileDetailViewModel by viewModels {
        viewModelFactory {
            PetProfileDetailViewModel(
                profileId,
                container.petProfileRepository,
                container.followRepository,
                container.communityRepository
            )
        }
    }

    private val activityAdapter = ProfileActivityAdapter { item ->
        val postId = item.postId ?: return@ProfileActivityAdapter
        findNavController().navigate(
            R.id.postDetailFragment,
            bundleOf("postId" to postId)
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPetProfileDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerActivities.adapter = activityAdapter
        collectFlow(viewModel.state) { state ->
            val profile = state.profile ?: return@collectFlow
            val context = requireContext()
            binding.txtAvatar.text = Species.emoji(profile.species)
            if (!profile.imageUri.isNullOrBlank()) {
                binding.imgPet.visible(true)
                binding.txtAvatar.visible(false)
                binding.imgPet.loadLocalImage(profile.imageUri!!)
            } else {
                binding.imgPet.visible(false)
                binding.txtAvatar.visible(true)
            }
            binding.txtPetName.text = profile.petName
            binding.txtOwner.text = getString(R.string.pet_profile_owner, profile.ownerName)
            binding.txtOwner.setOnClickListener {
                findNavController().navigate(
                    R.id.ownerProfileFragment,
                    bundleOf("ownerUserId" to profile.ownerUserId)
                )
            }
            binding.txtMeta.text = listOf(
                context.getString(Species.option(profile.species).labelRes),
                profile.breed
            ).filter { it.isNotBlank() }.joinToString(" • ")
            binding.txtFollowers.text = getString(
                R.string.profile_followers,
                state.followerCount
            )
            binding.txtBio.text = profile.bio
            binding.btnFollow.text = context.getString(
                if (state.isFollowing) R.string.follow_unfollow else R.string.follow_action
            )
            binding.btnFollow.setOnClickListener {
                viewLifecycleOwner.lifecycleScope.launch {
                    runCatching { viewModel.toggleFollow(profile) }
                        .onFailure { toast(getString(R.string.feature_error_generic)) }
                }
            }
            activityAdapter.submitList(state.activities)
            binding.txtNoActivities.visible(state.activities.isEmpty())
            binding.recyclerActivities.visible(state.activities.isNotEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
