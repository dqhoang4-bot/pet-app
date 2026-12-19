package com.pethealth.passport.ui.lostfound

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import coil.load
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.datepicker.MaterialDatePicker
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.DialogLostFoundSightingBinding
import com.pethealth.passport.databinding.FragmentLostFoundDetailBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

class LostFoundDetailFragment : Fragment() {
    private var _binding: FragmentLostFoundDetailBinding? = null
    private val binding get() = _binding!!
    private val reportId by lazy {
        requireArguments().getLong(LostFoundListFragment.ARG_REPORT_ID)
    }

    private val viewModel: LostFoundDetailViewModel by viewModels {
        viewModelFactory { LostFoundViewModels.detail(container, reportId) }
    }
    private val sightingsAdapter = SightingAdapter()
    private var currentReport: LostFoundReport? = null
    private var errorHandled = false
    private var sightingDialogBinding: DialogLostFoundSightingBinding? = null
    private var sightingImageUri: String? = null
    private var sightedAt: Long? = null

    private val pickSightingImage =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            uri ?: return@registerForActivityResult
            sightingImageUri = uri.toString()
            showSightingImage()
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLostFoundDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerSightings.adapter = sightingsAdapter
        binding.btnEdit.setOnClickListener {
            navigateLostFound(
                LostFoundListFragment.DESTINATION_EDIT,
                bundleOf(LostFoundListFragment.ARG_REPORT_ID to reportId)
            )
        }
        binding.btnMarkReunited.setOnClickListener { confirmStatusChange(reunited = true) }
        binding.btnCloseReport.setOnClickListener { confirmStatusChange(reunited = false) }
        binding.btnAddSighting.setOnClickListener { showSightingDialog() }

        collectFlow(viewModel.state) { state ->
            val report = state.report
            if (report != null) {
                currentReport = report
                bindReport(report)
                val isActive = report.status == LostFoundReport.STATUS_ACTIVE
                binding.ownerActions.visible(state.loaded && state.isOwner && isActive)
                binding.btnMarkReunited.isEnabled = isActive
                binding.btnCloseReport.isEnabled = isActive
                binding.sightingForm.visible(state.loaded && isActive)
                binding.txtSightingsEmpty.visible(state.sightings.isEmpty())
                binding.recyclerSightings.visible(state.sightings.isNotEmpty())
                sightingsAdapter.submitList(state.sightings)
            }
            if (state.loaded && report == null && !errorHandled) {
                errorHandled = true
                toast(getString(R.string.lost_found_report_not_found))
                findNavController().navigateUp()
            }
        }
        collectFlow(viewModel.loadError) { message ->
            if (message != null && !errorHandled) {
                errorHandled = true
                toast(getString(R.string.lost_found_report_not_found))
                findNavController().navigateUp()
            }
        }
    }

    private fun bindReport(report: LostFoundReport) {
        val context = requireContext()
        binding.txtTitle.text = report.petName.ifBlank {
            getString(R.string.lost_found_unknown_pet)
        }
        binding.txtKind.text = report.kindLabel(context)
        binding.txtStatus.bindLostFoundStatus(report.statusLabel(context), report.status)
        binding.txtMeta.text = context.getString(
            R.string.lost_found_report_meta,
            context.getString(Species.option(report.species).labelRes),
            report.location
        )
        binding.txtPetDetails.text = listOf(
            context.getString(Species.option(report.species).labelRes),
            report.breed.takeIf(String::isNotBlank),
            report.color.takeIf(String::isNotBlank)
        ).filterNotNull().joinToString(" • ")
        binding.txtFeatures.text = report.distinguishingFeatures.ifBlank {
            getString(R.string.lost_found_not_provided)
        }
        binding.txtOccurredAt.text = report.occurredAt?.let {
            context.getString(
                R.string.lost_found_occurred_at_value,
                formatLostFoundDateTime(it)
            )
        } ?: context.getString(R.string.lost_found_time_unknown)
        binding.txtDescription.text = report.description
        binding.txtContact.text = listOf(report.contactPhone, report.contactEmail)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { getString(R.string.lost_found_not_provided) }
        binding.txtEmoji.text = Species.emoji(report.species)

        val imageUri = report.imageUri
        binding.imgPhoto.visible(!imageUri.isNullOrBlank())
        binding.txtEmoji.visible(imageUri.isNullOrBlank())
        if (!imageUri.isNullOrBlank()) {
            val source: Any =
                if (imageUri.startsWith("content://") || imageUri.startsWith("file://")) {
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

    private fun showSightingDialog() {
        val report = currentReport ?: return
        if (report.status != LostFoundReport.STATUS_ACTIVE) {
            toast(getString(R.string.lost_found_sighting_unavailable))
            return
        }
        val dialogBinding = DialogLostFoundSightingBinding.inflate(layoutInflater)
        sightingDialogBinding = dialogBinding
        sightingImageUri = null
        sightedAt = null
        dialogBinding.editSightedAt.setOnClickListener {
            pickLostFoundDateTime(sightedAt) { selected ->
                sightedAt = selected
                dialogBinding.editSightedAt.setText(formatLostFoundDateTime(selected))
            }
        }
        dialogBinding.btnPickImage.setOnClickListener {
            pickSightingImage.launch("image/*")
        }
        dialogBinding.btnRemoveImage.setOnClickListener {
            sightingImageUri = null
            dialogBinding.imgPreview.setImageDrawable(null)
            dialogBinding.imgPreview.visible(false)
            dialogBinding.btnRemoveImage.visible(false)
        }
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.lost_found_add_sighting)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.lost_found_send_sighting, null)
            .create()
        dialog.setOnDismissListener {
            sightingDialogBinding = null
            sightingImageUri = null
            sightedAt = null
        }
        var submitting = false
        dialog.setOnShowListener {
            val submitButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            submitButton.setOnClickListener {
                if (submitting) return@setOnClickListener
                val location = dialogBinding.editLocation.text?.toString()?.trim().orEmpty()
                val description = dialogBinding.editDescription.text?.toString()?.trim().orEmpty()
                if (location.isBlank()) {
                    dialogBinding.inputLocation.error =
                        getString(R.string.lost_found_location_required)
                    return@setOnClickListener
                }
                dialogBinding.inputLocation.error = null
                if (description.isBlank()) {
                    dialogBinding.inputDescription.error =
                        getString(R.string.lost_found_description_required)
                    return@setOnClickListener
                }
                dialogBinding.inputDescription.error = null
                val sighting = LostFoundSighting(
                    reportId = report.id,
                    reporterUserId = "",
                    reporterName = "",
                    location = location,
                    sightedAt = sightedAt,
                    description = description,
                    imageUri = sightingImageUri,
                    contactPhone = dialogBinding.editContactPhone.text?.toString()?.trim().orEmpty(),
                    contactEmail = dialogBinding.editContactEmail.text?.toString()?.trim().orEmpty()
                )
                submitting = true
                submitButton.isEnabled = false
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        viewModel.addSighting(sighting)
                        toast(getString(R.string.lost_found_sighting_sent))
                        dialog.dismiss()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: IllegalStateException) {
                        toast(getString(R.string.lost_found_sighting_unavailable))
                    } catch (error: Exception) {
                        toast(getString(R.string.lost_found_sighting_failed))
                    } finally {
                        if (dialog.isShowing) {
                            submitting = false
                            submitButton.isEnabled = true
                        }
                    }
                }
            }
        }
        dialog.show()
    }

    private fun showSightingImage() {
        val selected = sightingImageUri ?: return
        val dialogBinding = sightingDialogBinding ?: return
        val source: Any = if (selected.startsWith("content://") || selected.startsWith("file://")) {
            Uri.parse(selected)
        } else {
            File(selected)
        }
        dialogBinding.imgPreview.load(source) {
            crossfade(true)
            placeholder(R.drawable.bg_image_placeholder)
            error(R.drawable.bg_image_placeholder)
        }
        dialogBinding.imgPreview.visible(true)
        dialogBinding.btnRemoveImage.visible(true)
    }

    private fun confirmStatusChange(reunited: Boolean) {
        val title = if (reunited) R.string.lost_found_reunited_title
        else R.string.lost_found_close_title
        val message = if (reunited) R.string.lost_found_reunited_confirm
        else R.string.lost_found_close_confirm
        AlertDialog.Builder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_confirm) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    try {
                        if (reunited) viewModel.markReunited() else viewModel.closeReport()
                        toast(
                            getString(
                                if (reunited) R.string.lost_found_report_reunited
                                else R.string.lost_found_report_closed
                            )
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Exception) {
                        toast(getString(R.string.lost_found_action_failed))
                    }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
        sightingDialogBinding = null
    }
}
