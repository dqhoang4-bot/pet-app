package com.pethealth.passport.ui.adoption

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import coil.load
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentAdoptionDetailBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

class AdoptionDetailFragment : Fragment() {
    private var _binding: FragmentAdoptionDetailBinding? = null
    private val binding get() = _binding!!
    private val listingId by lazy {
        requireArguments().getLong(AdoptionListFragment.ARG_LISTING_ID)
    }

    private val viewModel: AdoptionDetailViewModel by viewModels {
        viewModelFactory { AdoptionViewModels.detail(container, listingId) }
    }
    private val applicationsAdapter = AdoptionApplicationAdapter(
        onAccept = ::confirmAccept,
        onReject = ::confirmReject
    )
    private var errorHandled = false
    private var currentListing: AdoptionListing? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdoptionDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerApplications.adapter = applicationsAdapter
        binding.btnEdit.setOnClickListener {
            navigateAdoption(
                AdoptionListFragment.DESTINATION_EDIT,
                bundleOf(AdoptionListFragment.ARG_LISTING_ID to listingId)
            )
        }
        binding.btnCloseListing.setOnClickListener { confirmClose() }
        binding.btnDeleteListing.setOnClickListener { confirmDelete() }
        binding.btnApply.setOnClickListener { submitApplication() }

        collectFlow(viewModel.state) { state ->
            val listing = state.listing
            if (listing != null) {
                currentListing = listing
                bindListing(listing)
                val isClosed = listing.status == AdoptionListing.STATUS_ADOPTED ||
                    listing.status == AdoptionListing.STATUS_CLOSED
                binding.ownerActions.visible(state.loaded && state.isOwner)
                binding.btnEdit.visible(state.loaded && state.isOwner && !isClosed)
                binding.ownerApplications.visible(state.loaded && state.isOwner)
                binding.btnCloseListing.isEnabled =
                    listing.status != AdoptionListing.STATUS_ADOPTED &&
                        listing.status != AdoptionListing.STATUS_CLOSED
                binding.applicationForm.visible(
                    state.loaded && !state.isOwner &&
                        listing.status != AdoptionListing.STATUS_ADOPTED &&
                        listing.status != AdoptionListing.STATUS_CLOSED
                )
                binding.txtApplicationUnavailable.visible(
                    state.loaded && !state.isOwner &&
                        (listing.status == AdoptionListing.STATUS_ADOPTED ||
                            listing.status == AdoptionListing.STATUS_CLOSED)
                )
                applicationsAdapter.submitList(state.applications)
                binding.txtApplicationsEmpty.visible(
                    state.loaded && state.isOwner && state.applications.isEmpty()
                )
                binding.recyclerApplications.visible(
                    state.loaded && state.isOwner && state.applications.isNotEmpty()
                )
            }
            if (state.loaded && listing == null && !errorHandled) {
                errorHandled = true
                toast(getString(R.string.adoption_listing_not_found))
                findNavController().navigateUp()
            }
        }
        collectFlow(viewModel.loadError) { message ->
            if (message != null && !errorHandled) {
                errorHandled = true
                toast(getString(R.string.adoption_listing_not_found))
                findNavController().navigateUp()
            }
        }
    }

    private fun bindListing(listing: AdoptionListing) {
        val context = requireContext()
        binding.txtTitle.text = listing.title
        binding.txtPetName.text = listing.petName
        binding.txtMeta.text = context.getString(
            R.string.adoption_listing_meta,
            context.getString(Species.option(listing.species).labelRes),
            listing.breed.ifBlank { getString(R.string.adoption_breed_unknown) },
            listing.creatorName
        )
        binding.txtGender.text = context.getString(
            when (listing.gender) {
                "male" -> R.string.gender_male
                "female" -> R.string.gender_female
                else -> R.string.gender_unknown
            }
        )
        binding.txtAge.text = listing.ageMonths?.let {
            context.resources.getQuantityString(R.plurals.adoption_age_months, it, it)
        } ?: context.getString(R.string.adoption_age_unknown)
        binding.txtDescription.text = listing.description
        binding.txtReason.text = listing.reason.ifBlank { getString(R.string.adoption_not_provided) }
        binding.txtRequirements.text =
            listing.requirements.ifBlank { getString(R.string.adoption_not_provided) }
        binding.txtContact.text = listOf(listing.contactPhone, listing.contactEmail)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { getString(R.string.adoption_not_provided) }
        binding.txtStatus.bindAdoptionStatus(listing.statusLabel(context), listing.status)
        binding.txtEmoji.text = Species.emoji(listing.species)

        val imageUri = listing.imageUri
        binding.imgPhoto.visible(!imageUri.isNullOrBlank())
        binding.txtEmoji.visible(imageUri.isNullOrBlank())
        if (!imageUri.isNullOrBlank()) {
            val source: Any = if (imageUri.startsWith("content://") || imageUri.startsWith("file://")) {
                Uri.parse(imageUri)
            } else {
                File(imageUri)
            }
            binding.imgPhoto.load(source) {
                crossfade(true)
                placeholder(R.drawable.bg_image_placeholder)
                error(R.drawable.bg_image_placeholder)
            }
        } else {
            binding.imgPhoto.setImageDrawable(null)
        }
    }

    private fun submitApplication() {
        binding.inputApplicationMessage.error = null
        binding.btnApply.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                viewModel.apply(
                    phone = binding.editApplicantPhone.text?.toString()?.trim().orEmpty(),
                    email = binding.editApplicantEmail.text?.toString()?.trim().orEmpty(),
                    message = binding.editApplicantMessage.text?.toString()?.trim().orEmpty()
                )
                toast(getString(R.string.adoption_application_sent))
                binding.editApplicantMessage.setText("")
            } catch (error: CancellationException) {
                throw error
            } catch (error: IllegalStateException) {
                toast(getString(R.string.adoption_application_unavailable))
            } catch (error: Exception) {
                toast(getString(R.string.adoption_application_failed))
            } finally {
                _binding?.btnApply?.isEnabled =
                    currentListing?.status != AdoptionListing.STATUS_ADOPTED &&
                        currentListing?.status != AdoptionListing.STATUS_CLOSED
            }
        }
    }

    private fun confirmAccept(applicationId: Long) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.adoption_accept_title)
            .setMessage(R.string.adoption_accept_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.adoption_accept) { _, _ ->
                performApplicationAction { viewModel.accept(applicationId) }
            }
            .show()
    }

    private fun confirmReject(applicationId: Long) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.adoption_reject_title)
            .setMessage(R.string.adoption_reject_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.adoption_reject) { _, _ ->
                performApplicationAction { viewModel.reject(applicationId) }
            }
            .show()
    }

    private fun performApplicationAction(action: suspend () -> Unit) {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                action()
                toast(getString(R.string.adoption_application_updated))
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                toast(getString(R.string.adoption_action_failed))
            }
        }
    }

    private fun confirmClose() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.adoption_close_title)
            .setMessage(R.string.adoption_close_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_close) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        viewModel.close()
                        toast(getString(R.string.adoption_listing_closed))
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        toast(getString(R.string.adoption_action_failed))
                    }
                }
            }
            .show()
    }

    private fun confirmDelete() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.adoption_delete_title)
            .setMessage(R.string.adoption_delete_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    errorHandled = true
                    try {
                        viewModel.delete()
                        toast(getString(R.string.adoption_listing_deleted))
                        findNavController().navigateUp()
                    } catch (error: CancellationException) {
                        errorHandled = false
                        throw error
                    } catch (error: Exception) {
                        errorHandled = false
                        toast(getString(R.string.adoption_action_failed))
                    }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

}
