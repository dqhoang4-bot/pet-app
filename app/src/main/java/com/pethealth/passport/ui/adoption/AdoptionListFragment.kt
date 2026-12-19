package com.pethealth.passport.ui.adoption

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentAdoptionListBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible

class AdoptionListFragment : Fragment() {
    private var _binding: FragmentAdoptionListBinding? = null
    private val binding get() = _binding!!
    private val showingMyApplications by lazy {
        arguments?.getBoolean(ARG_SHOW_MY_APPLICATIONS) == true
    }
    private val showingMyListings by lazy {
        arguments?.getBoolean(ARG_MY_LISTINGS) == true
    }

    private val viewModel: AdoptionListViewModel by viewModels {
        viewModelFactory { AdoptionViewModels.list(container, showingMyListings) }
    }

    private val listingAdapter = AdoptionListingAdapter { listing ->
        navigateAdoption(
            DESTINATION_DETAIL,
            bundleOf(ARG_LISTING_ID to listing.id)
        )
    }
    private val applicationsAdapter = MyAdoptionApplicationAdapter()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdoptionListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerListings.adapter = listingAdapter
        binding.recyclerMyApplications.adapter = applicationsAdapter
        binding.chipStatus.isSingleSelection = true
        binding.chipStatus.isSelectionRequired = true
        binding.chipSpecies.isSingleSelection = true
        binding.chipSpecies.isSelectionRequired = true

        buildFilters()
        binding.btnMyApplications.setOnClickListener {
            if (showingMyApplications) {
                findNavController().navigateUp()
            } else {
                navigateAdoption(
                    DESTINATION_MY_APPLICATIONS,
                    bundleOf(ARG_SHOW_MY_APPLICATIONS to true)
                )
            }
        }
        binding.fabCreate.setOnClickListener {
            navigateAdoption(DESTINATION_EDIT, bundleOf(ARG_LISTING_ID to 0L))
        }
        viewModel.showMyApplications(showingMyApplications)

        collectFlow(viewModel.state) { state ->
            binding.txtScreenTitle.text = getString(
                when {
                    state.showingMyApplications -> R.string.adoption_my_applications
                    showingMyListings -> R.string.adoption_my_listings
                    else -> R.string.adoption_title
                }
            )
            binding.btnMyApplications.text = getString(
                if (state.showingMyApplications) R.string.adoption_back_to_listings
                else R.string.adoption_my_applications
            )

            binding.filterGroup.visible(!state.showingMyApplications)
            binding.fabCreate.visible(!state.showingMyApplications && !showingMyListings)
            binding.recyclerListings.visible(!state.showingMyApplications && state.listings.isNotEmpty())
            binding.recyclerMyApplications.visible(
                state.showingMyApplications && state.applications.isNotEmpty()
            )
            binding.txtEmpty.visible(
                if (state.showingMyApplications) state.applications.isEmpty()
                else state.listings.isEmpty()
            )
            binding.txtEmpty.text = getString(
                if (state.showingMyApplications) R.string.adoption_my_applications_empty
                else R.string.adoption_list_empty
            )
            listingAdapter.submitList(state.listings)
            applicationsAdapter.submitList(state.applications)
        }
    }

    private fun buildFilters() {
        addFilterChip(
            binding.chipStatus,
            getString(R.string.adoption_filter_all),
            null,
            checked = true
        )
        listOf(
            AdoptionListing.STATUS_AVAILABLE to R.string.adoption_status_available,
            AdoptionListing.STATUS_ADOPTED to R.string.adoption_status_adopted,
            AdoptionListing.STATUS_CLOSED to R.string.adoption_status_closed
        ).forEach { (status, label) ->
            addFilterChip(binding.chipStatus, getString(label), status)
        }
        binding.chipStatus.setOnCheckedStateChangeListener { group, checkedIds ->
            val chip = group.findViewById<Chip>(checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener)
            viewModel.setStatusFilter(chip.tag as? String)
        }

        addFilterChip(
            binding.chipSpecies,
            getString(R.string.adoption_filter_all),
            null,
            checked = true
        )
        Species.all.forEach { species ->
            addFilterChip(
                binding.chipSpecies,
                getString(species.labelRes),
                species.key
            )
        }
        binding.chipSpecies.setOnCheckedStateChangeListener { group, checkedIds ->
            val chip = group.findViewById<Chip>(checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener)
            viewModel.setSpeciesFilter(chip.tag as? String)
        }
    }

    private fun addFilterChip(
        group: com.google.android.material.chip.ChipGroup,
        label: String,
        value: String?,
        checked: Boolean = false
    ) {
        group.addView(
            Chip(requireContext()).apply {
                text = label
                isCheckable = true
                tag = value
                isChecked = checked
            }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_LISTING_ID = "listingId"
        const val ARG_SHOW_MY_APPLICATIONS = "showMyApplications"
        const val ARG_MY_LISTINGS = "myListings"
        const val DESTINATION_LIST = "adoptionListFragment"
        const val DESTINATION_MY_APPLICATIONS = "adoptionMyApplicationsFragment"
        const val DESTINATION_DETAIL = "adoptionDetailFragment"
        const val DESTINATION_EDIT = "adoptionEditFragment"
    }
}
