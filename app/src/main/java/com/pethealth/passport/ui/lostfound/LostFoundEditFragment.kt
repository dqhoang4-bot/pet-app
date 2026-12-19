package com.pethealth.passport.ui.lostfound

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import coil.load
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentLostFoundEditBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import com.pethealth.passport.util.Dates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

class LostFoundEditFragment : Fragment() {
    private var _binding: FragmentLostFoundEditBinding? = null
    private val binding get() = _binding!!
    private val reportId by lazy {
        arguments?.getLong(LostFoundListFragment.ARG_REPORT_ID) ?: 0L
    }

    private val viewModel: LostFoundEditViewModel by viewModels {
        viewModelFactory { LostFoundViewModels.edit(container, reportId) }
    }

    private var currentReport: LostFoundReport? = null
    private var pets: List<Pet> = emptyList()
    private var selectedPetId: Long? = null
    private var kind = LostFoundReport.KIND_LOST
    private var species = Species.all.first().key
    private var occurredAt: Long? = null
    private var imageUri: String? = null
    private var initialized = false
    private var loadErrorHandled = false

    private val pickImage =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            uri ?: return@registerForActivityResult
            imageUri = uri.toString()
            showImage()
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLostFoundEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        kind = arguments?.getString(LostFoundListFragment.ARG_INITIAL_KIND)
            ?: LostFoundReport.KIND_LOST
        setupDropdowns()
        binding.txtHeader.text = getString(
            if (reportId == 0L) R.string.lost_found_create_title
            else R.string.lost_found_edit_title
        )
        binding.editOccurredAt.setOnClickListener {
            pickLostFoundDateTime(occurredAt) { selected ->
                occurredAt = selected
                binding.editOccurredAt.setText(Dates.format(selected, DATE_PATTERN))
            }
        }
        binding.btnPickImage.setOnClickListener { pickImage.launch("image/*") }
        binding.btnRemoveImage.setOnClickListener {
            imageUri = null
            binding.imgPhoto.setImageDrawable(null)
            binding.imgPhoto.visible(false)
            binding.btnRemoveImage.visible(false)
        }
        binding.btnSave.setOnClickListener { save() }

        collectFlow(viewModel.pets) { items ->
            pets = items
            val noPetLabel = getString(R.string.lost_found_no_pet_link)
            binding.actvPet.setAdapter(
                ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_list_item_1,
                    listOf(noPetLabel) +
                        items.map { pet -> getString(R.string.lost_found_pet_choice, pet.name) }
                )
            )
            bindPetSelection()
        }
        collectFlow(viewModel.report) { report ->
            if (!initialized && report != null) {
                initialized = true
                bindReport(report)
            }
        }
        collectFlow(viewModel.loadError) { message ->
            if (message != null && !loadErrorHandled) {
                loadErrorHandled = true
                toast(getString(R.string.lost_found_permission_denied))
                findNavController().navigateUp()
            }
        }
        collectFlow(viewModel.loaded) { loaded ->
            if (loaded && reportId > 0L && viewModel.report.value == null &&
                viewModel.loadError.value == null && !loadErrorHandled
            ) {
                loadErrorHandled = true
                toast(getString(R.string.lost_found_report_not_found))
                findNavController().navigateUp()
            }
        }
    }

    private fun setupDropdowns() {
        val kindKeys = listOf(LostFoundReport.KIND_LOST, LostFoundReport.KIND_FOUND)
        val kindLabels = listOf(
            getString(R.string.lost_found_kind_lost),
            getString(R.string.lost_found_kind_found)
        )
        binding.actvKind.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, kindLabels)
        )
        binding.actvKind.setOnItemClickListener { _, _, position, _ ->
            kind = kindKeys[position]
        }
        bindKindLabel()

        val speciesLabels = Species.all.map { getString(it.labelRes) }
        binding.actvSpecies.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, speciesLabels)
        )
        binding.actvSpecies.setText(speciesLabels.first(), false)
        binding.actvSpecies.setOnItemClickListener { _, _, position, _ ->
            species = Species.all[position].key
        }
        binding.actvPet.setOnItemClickListener { _, _, position, _ ->
            if (position == 0) {
                selectedPetId = null
            } else {
                pets.getOrNull(position - 1)?.let(::fillFromPet)
            }
        }
    }

    private fun bindKindLabel() {
        val label = when (kind) {
            LostFoundReport.KIND_FOUND -> R.string.lost_found_kind_found
            else -> R.string.lost_found_kind_lost
        }
        binding.actvKind.setText(getString(label), false)
    }

    private fun fillFromPet(pet: Pet) {
        selectedPetId = pet.id
        binding.editPetName.setText(pet.name)
        binding.editBreed.setText(pet.breed)
        binding.editColor.setText(pet.color)
        species = pet.species
        val speciesIndex = Species.all.indexOfFirst { it.key == species }.coerceAtLeast(0)
        binding.actvSpecies.setText(getString(Species.all[speciesIndex].labelRes), false)
        pet.photoUri?.takeIf(String::isNotBlank)?.let {
            imageUri = it
            showImage()
        }
    }

    private fun bindPetSelection() {
        val selectedId = selectedPetId
        val selectedPet = pets.firstOrNull { it.id == selectedId }
        binding.actvPet.setText(
            selectedPet?.let { getString(R.string.lost_found_pet_choice, it.name) }
                ?: getString(R.string.lost_found_no_pet_link),
            false
        )
    }

    private fun bindReport(report: LostFoundReport) {
        currentReport = report
        selectedPetId = report.petId
        kind = report.kind
        species = report.species
        occurredAt = report.occurredAt
        imageUri = report.imageUri
        binding.editPetName.setText(report.petName)
        binding.editBreed.setText(report.breed)
        binding.editColor.setText(report.color)
        binding.editFeatures.setText(report.distinguishingFeatures)
        binding.editLocation.setText(report.location)
        binding.editOccurredAt.setText(report.occurredAt?.let { Dates.format(it, DATE_PATTERN) }.orEmpty())
        binding.editDescription.setText(report.description)
        binding.editContactPhone.setText(report.contactPhone)
        binding.editContactEmail.setText(report.contactEmail)
        bindPetSelection()
        bindKindLabel()
        val speciesIndex = Species.all.indexOfFirst { it.key == report.species }.coerceAtLeast(0)
        binding.actvSpecies.setText(getString(Species.all[speciesIndex].labelRes), false)
        showImage()
    }

    private fun showImage() {
        val selected = imageUri
        if (selected.isNullOrBlank()) {
            binding.imgPhoto.visible(false)
            binding.btnRemoveImage.visible(false)
            return
        }
        val source: Any = if (selected.startsWith("content://") || selected.startsWith("file://")) {
            Uri.parse(selected)
        } else {
            File(selected)
        }
        binding.imgPhoto.load(source) {
            crossfade(true)
            placeholder(R.drawable.bg_image_placeholder)
            error(R.drawable.bg_image_placeholder)
        }
        binding.imgPhoto.visible(true)
        binding.btnRemoveImage.visible(true)
    }

    private fun save() {
        val petName = binding.editPetName.text?.toString()?.trim().orEmpty()
        val location = binding.editLocation.text?.toString()?.trim().orEmpty()
        val description = binding.editDescription.text?.toString()?.trim().orEmpty()
        if (location.isBlank()) {
            binding.inputLocation.error = getString(R.string.lost_found_location_required)
            return
        }
        binding.inputLocation.error = null
        if (description.isBlank()) {
            binding.inputDescription.error = getString(R.string.lost_found_description_required)
            return
        }
        binding.inputDescription.error = null

        val existing = currentReport
        val report = LostFoundReport(
            id = existing?.id ?: 0L,
            kind = kind,
            status = existing?.status ?: LostFoundReport.STATUS_ACTIVE,
            petId = selectedPetId,
            creatorUserId = existing?.creatorUserId.orEmpty(),
            petName = petName,
            species = species,
            breed = binding.editBreed.text?.toString()?.trim().orEmpty(),
            color = binding.editColor.text?.toString()?.trim().orEmpty(),
            distinguishingFeatures = binding.editFeatures.text?.toString()?.trim().orEmpty(),
            imageUri = imageUri,
            location = location,
            occurredAt = occurredAt,
            description = description,
            contactPhone = binding.editContactPhone.text?.toString()?.trim().orEmpty(),
            contactEmail = binding.editContactEmail.text?.toString()?.trim().orEmpty(),
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        binding.btnSave.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                viewModel.save(report)
                toast(getString(R.string.lost_found_report_saved))
                findNavController().navigateUp()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                toast(getString(R.string.lost_found_save_failed))
            } finally {
                _binding?.btnSave?.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val DATE_PATTERN = "dd/MM/yyyy HH:mm"
    }
}
