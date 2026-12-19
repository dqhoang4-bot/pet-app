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
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.pethealth.passport.R
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentFollowingBinding
import com.pethealth.passport.databinding.FragmentPetDiscoveryBinding
import com.pethealth.passport.databinding.ItemPetProfileBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.loadLocalImage
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class PetDiscoveryFragment : Fragment() {

    private var _binding: FragmentPetDiscoveryBinding? = null
    private val binding get() = _binding!!
    private var lastBreeds: List<String> = emptyList()
    private var chipsReady = false
    private var sortChipsReady = false

    private val viewModel: PetDiscoveryViewModel by viewModels {
        viewModelFactory {
            PetDiscoveryViewModel(container.petProfileRepository, container.followRepository)
        }
    }

    private val adapter = createPetProfileAdapter(
        onOpen = { card -> openProfile(card.profile.id) },
        onToggleFollow = { card -> toggleFollow(card) }
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPetDiscoveryBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerProfiles.adapter = adapter
        binding.btnFollowing.setOnClickListener {
            findNavController().navigate(R.id.followingFragment)
        }
        binding.editSearch.addTextChangedListener(
            object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) {
                    viewModel.setSearchQuery(s?.toString().orEmpty())
                }
            }
        )
        buildSpeciesChips()
        buildSortChips()
        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.cards)
            binding.txtEmpty.visible(state.cards.isEmpty())
            binding.recyclerProfiles.visible(state.cards.isNotEmpty())
            if (state.breeds != lastBreeds) {
                lastBreeds = state.breeds
                buildBreedChips(state.breeds)
            }
        }
    }

    private fun buildSortChips() {
        val group = binding.chipSort
        group.removeAllViews()
        val options = listOf(
            DiscoverySort.RECENT to R.string.discovery_sort_recent,
            DiscoverySort.MOST_FOLLOWED to R.string.discovery_sort_most_followed
        )
        options.forEachIndexed { index, (sort, labelRes) ->
            val chip = Chip(requireContext()).apply {
                text = getString(labelRes)
                isCheckable = true
                tag = sort
                isChecked = index == 0
                setOnClickListener { viewModel.setSort(sort) }
            }
            group.addView(chip)
        }
        sortChipsReady = true
        group.setOnCheckedStateChangeListener { chipGroup, checkedIds ->
            if (!sortChipsReady) return@setOnCheckedStateChangeListener
            val chip = chipGroup.findViewById<Chip>(checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener)
            (chip.tag as? DiscoverySort)?.let { viewModel.setSort(it) }
        }
    }

    private fun buildSpeciesChips() {
        val group = binding.chipSpecies
        group.removeAllViews()
        addChip(group, getString(R.string.community_all), null, selected = true)
        Species.all.forEach { option ->
            addChip(group, getString(option.labelRes), option.key)
        }
        group.setOnCheckedStateChangeListener { chipGroup, checkedIds ->
            if (!chipsReady) return@setOnCheckedStateChangeListener
            val chip = chipGroup.findViewById<Chip>(checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener)
            viewModel.setSpeciesFilter(chip.tag as? String)
        }
        chipsReady = true
    }

    private fun buildBreedChips(breeds: List<String>) {
        val group = binding.chipBreed
        group.removeAllViews()
        addChip(group, getString(R.string.community_all), null, selected = true)
        breeds.forEach { breed -> addChip(group, breed, breed) }
        group.setOnCheckedStateChangeListener { chipGroup, checkedIds ->
            val chip = chipGroup.findViewById<Chip>(checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener)
            viewModel.setBreedFilter(chip.tag as? String)
        }
    }

    private fun addChip(
        group: com.google.android.material.chip.ChipGroup,
        label: String,
        value: String?,
        selected: Boolean = false
    ) {
        group.addView(
            Chip(requireContext()).apply {
                text = label
                isCheckable = true
                tag = value
                isChecked = selected
            }
        )
    }

    private fun openProfile(profileId: Long) {
        findNavController().navigate(
            R.id.petProfileDetailFragment,
            bundleOf("profileId" to profileId)
        )
    }

    private fun toggleFollow(card: PetProfileCard) {
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching { viewModel.toggleFollow(card) }
                .onFailure { toast(getString(R.string.feature_error_generic)) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

class FollowingFragment : Fragment() {

    private var _binding: FragmentFollowingBinding? = null
    private val binding get() = _binding!!

    private val viewModel: FollowingViewModel by viewModels {
        viewModelFactory {
            FollowingViewModel(container.petProfileRepository, container.followRepository)
        }
    }

    private val adapter = FollowingAdapter(
        onClick = { item ->
            if (item.type == "PET" && item.profileId != null) {
                findNavController().navigate(
                    R.id.petProfileDetailFragment,
                    bundleOf("profileId" to item.profileId)
                )
            } else {
                findNavController().navigate(
                    R.id.ownerProfileFragment,
                    bundleOf("ownerUserId" to item.ownerUserId)
                )
            }
        },
        onUnfollow = { item ->
            viewLifecycleOwner.lifecycleScope.launch {
                runCatching { viewModel.unfollow(item) }
                    .onFailure { toast(getString(R.string.feature_error_generic)) }
            }
        }
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFollowingBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerFollowing.adapter = adapter
        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.items)
            binding.txtEmpty.visible(state.items.isEmpty())
            binding.recyclerFollowing.visible(state.items.isNotEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

internal fun createPetProfileAdapter(
    onOpen: (PetProfileCard) -> Unit,
    onToggleFollow: (PetProfileCard) -> Unit
): PetProfileAdapter = PetProfileAdapter(onOpen, onToggleFollow)

internal class PetProfileAdapter(
    private val onOpen: (PetProfileCard) -> Unit,
    private val onToggleFollow: (PetProfileCard) -> Unit
) : ListAdapter<PetProfileCard, PetProfileAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemPetProfileBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemPetProfileBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val card = getItem(position)
        val profile = card.profile
        val context = holder.binding.root.context
        with(holder.binding) {
            txtAvatar.text = Species.emoji(profile.species)
            if (!profile.imageUri.isNullOrBlank()) {
                imgPet.visible(true)
                txtAvatar.visible(false)
                imgPet.loadLocalImage(profile.imageUri!!)
            } else {
                imgPet.visible(false)
                txtAvatar.visible(true)
            }
            txtPetName.text = profile.petName
            txtOwner.text = profile.ownerName
            txtMeta.text = listOf(
                context.getString(Species.option(profile.species).labelRes),
                profile.breed,
                context.getString(R.string.profile_followers, card.followerCount)
            ).filter { it.isNotBlank() }.joinToString(" • ")
            txtDemoBadge.visible(profile.ownerUserId.startsWith("seed-"))
            txtBio.text = profile.bio
            btnFollow.text = context.getString(
                if (card.isFollowing) R.string.follow_unfollow else R.string.follow_action
            )
            btnFollow.setOnClickListener { onToggleFollow(card) }
            root.setOnClickListener { onOpen(card) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<PetProfileCard>() {
            override fun areItemsTheSame(a: PetProfileCard, b: PetProfileCard) =
                a.profile.id == b.profile.id

            override fun areContentsTheSame(a: PetProfileCard, b: PetProfileCard) = a == b
        }
    }
}
