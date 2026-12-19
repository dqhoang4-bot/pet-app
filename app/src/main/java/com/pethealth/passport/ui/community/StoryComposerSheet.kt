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
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentStoryComposerSheetBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.loadLocalImage
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class StoryComposerSheet : BottomSheetDialogFragment() {

    private var _binding: FragmentStoryComposerSheetBinding? = null
    private val binding get() = _binding!!

    private val viewModel: StoryComposerViewModel by viewModels {
        viewModelFactory {
            StoryComposerViewModel(container.storyRepository, container.petRepository)
        }
    }

    private var imageUri: String? = null
    private var pets: List<Pet> = emptyList()
    private var petIds: List<Long> = emptyList()
    private var selectedPetId: Long? = null

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri ?: return@registerForActivityResult
        imageUri = uri.toString()
        binding.imgPreview.visible(true)
        binding.imgPreview.loadLocalImage(imageUri!!)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStoryComposerSheetBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnPickImage.setOnClickListener { pickImage.launch("image/*") }
        binding.btnPublishStory.setOnClickListener { publish() }
        collectFlow(viewModel.pets) { items ->
            pets = items
            bindPets()
        }
    }

    private fun bindPets() {
        val labels = mutableListOf(getString(R.string.community_no_pet_attached))
        labels.addAll(pets.map { "${it.name} (${getString(Species.option(it.species).labelRes)})" })
        petIds = pets.map { it.id }
        binding.actvStoryPet.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        if (selectedPetId == null || selectedPetId !in petIds) {
            selectedPetId = null
            binding.actvStoryPet.setText(labels.first(), false)
        }
        binding.actvStoryPet.setOnItemClickListener { _, _, position, _ ->
            selectedPetId = if (position == 0) null else petIds.getOrNull(position - 1)
        }
    }

    private fun publish() {
        val image = imageUri
        if (image.isNullOrBlank()) {
            toast(getString(R.string.story_image_required))
            return
        }
        val pet = pets.firstOrNull { it.id == selectedPetId }
        val caption = binding.editCaption.text?.toString()?.trim().orEmpty()
        binding.btnPublishStory.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            runCatching {
                viewModel.publish(
                    imageUri = image,
                    caption = caption,
                    petName = pet?.name.orEmpty(),
                    species = pet?.species ?: "other"
                )
            }.onSuccess {
                toast(getString(R.string.story_posted))
                dismiss()
            }.onFailure {
                toast(getString(R.string.feature_error_generic))
                _binding?.btnPublishStory?.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
