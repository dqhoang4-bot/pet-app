package com.pethealth.passport.ui.community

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
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentPostComposerBinding
import com.pethealth.passport.ui.common.ImageStripAdapter
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class PostComposerFragment : Fragment() {

    private var _binding: FragmentPostComposerBinding? = null
    private val binding get() = _binding!!

    private val viewModel: PostComposerViewModel by viewModels {
        viewModelFactory {
            PostComposerViewModel(container.communityRepository, container.petRepository)
        }
    }

    private val selectedImages = mutableListOf<String>()
    private val imagesAdapter = ImageStripAdapter { uri ->
        selectedImages.remove(uri)
        renderImages()
    }

    private var pets: List<Pet> = emptyList()
    private var petIds: List<Long> = emptyList()
    private var selectedPetId: Long? = null

    private val pickImages = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        val remaining = (CommunityRepositoryLimits.MAX_POST_IMAGES - selectedImages.size)
            .coerceAtLeast(0)
        uris.take(remaining).forEach { uri ->
            val value = uri.toString()
            if (value !in selectedImages) selectedImages.add(value)
        }
        if (uris.size > remaining) {
            toast(
                getString(
                    R.string.community_image_limit,
                    CommunityRepositoryLimits.MAX_POST_IMAGES
                )
            )
        }
        renderImages()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentPostComposerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerImages.adapter = imagesAdapter
        binding.btnPickImages.setOnClickListener { pickImages.launch("image/*") }
        binding.btnPublish.setOnClickListener { publish() }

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

    private fun renderImages() {
        imagesAdapter.submitList(selectedImages.toList())
        binding.recyclerImages.visible(selectedImages.isNotEmpty())
    }

    private fun publish() {
        val content = binding.editContent.text?.toString()?.trim().orEmpty()
        if (content.isBlank()) {
            binding.inputContent.error = getString(R.string.community_content_required)
            return
        }
        binding.inputContent.error = null
        val pet = pets.firstOrNull { it.id == selectedPetId }
        val visibility = if (binding.chkPrivate.isChecked) {
            Post.VISIBILITY_PRIVATE
        } else {
            Post.VISIBILITY_PUBLIC
        }
        binding.btnPublish.isEnabled = false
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
                toast(getString(R.string.community_posted))
                findNavController().navigateUp()
            }.onFailure {
                toast(getString(R.string.community_publish_error))
                _binding?.btnPublish?.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

private object CommunityRepositoryLimits {
    const val MAX_POST_IMAGES = 10
}
