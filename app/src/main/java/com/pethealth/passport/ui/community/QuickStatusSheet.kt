package com.pethealth.passport.ui.community

import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.QuickStatus
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentQuickStatusSheetBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.loadLocalImage
import com.pethealth.passport.ui.common.quickStatusLabel
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class QuickStatusSheet : BottomSheetDialogFragment() {

    private var _binding: FragmentQuickStatusSheetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: QuickStatusViewModel by viewModels {
        viewModelFactory {
            QuickStatusViewModel(container.communityRepository, container.petRepository)
        }
    }

    private var pets: List<Pet> = emptyList()
    private var petIds: List<Long> = emptyList()
    private var selectedPetId: Long? = null
    private var imageUri: String? = null
    private var statusKey: String = QuickStatus.KEY_WALKING

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri ?: return@registerForActivityResult
        imageUri = uri.toString()
        binding.imgPreview.visible(true)
        binding.imgPreview.loadLocalImage(imageUri!!)
        binding.btnRemoveImage.visible(true)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentQuickStatusSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.txtIdentity.text = getString(
            R.string.quick_status_as_user,
            container.settings.ownerName
        )
        buildPresets()
        binding.btnPickImage.setOnClickListener { pickImage.launch("image/*") }
        binding.btnRemoveImage.setOnClickListener {
            imageUri = null
            binding.imgPreview.visible(false)
            binding.btnRemoveImage.visible(false)
        }
        binding.btnPublishStatus.setOnClickListener { publish() }
        collectFlow(viewModel.pets) { items ->
            pets = items
            bindPets()
        }
    }

    private fun bindPets() {
        val labels = mutableListOf(getString(R.string.community_no_pet_attached))
        labels.addAll(pets.map { "${it.name} (${getString(Species.option(it.species).labelRes)})" })
        petIds = pets.map { it.id }
        binding.actvPet.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        if (selectedPetId == null || selectedPetId !in petIds) {
            selectedPetId = null
            binding.actvPet.setText(labels.first(), false)
        }
        binding.actvPet.setOnItemClickListener { _, _, position, _ ->
            selectedPetId = if (position == 0) null else petIds.getOrNull(position - 1)
        }
    }

    private fun buildPresets() {
        val context = requireContext()
        QuickStatus.PRESETS.forEach { key ->
            val chip = Chip(context).apply {
                text = quickStatusLabel(context, key)
                isCheckable = false
                setOnClickListener {
                    statusKey = key
                    binding.editStatus.setText(quickStatusLabel(context, key))
                    binding.inputStatus.error = null
                }
            }
            binding.chipPresets.addView(chip)
        }
    }

    private fun publish() {
        val content = binding.editStatus.text?.toString()?.trim().orEmpty()
        if (content.isBlank()) {
            binding.inputStatus.error = getString(R.string.community_content_required)
            return
        }
        binding.inputStatus.error = null
        val pet = pets.firstOrNull { it.id == selectedPetId }
        binding.btnPublishStatus.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                viewModel.publish(
                    statusKey = statusKey,
                    content = content,
                    petId = pet?.id,
                    petName = pet?.name.orEmpty(),
                    species = pet?.species ?: "other",
                    imageUri = imageUri
                )
            }.onSuccess {
                toast(getString(R.string.quick_status_posted))
                dismiss()
            }.onFailure {
                toast(getString(R.string.feature_error_generic))
                _binding?.btnPublishStatus?.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
