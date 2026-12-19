package com.pethealth.passport.ui.adoption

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
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.FragmentAdoptionEditBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

class AdoptionEditFragment : Fragment() {
    private var _binding: FragmentAdoptionEditBinding? = null
    private val binding get() = _binding!!
    private val listingId by lazy {
        arguments?.getLong(AdoptionListFragment.ARG_LISTING_ID) ?: 0L
    }

    private val viewModel: AdoptionEditViewModel by viewModels {
        viewModelFactory { AdoptionViewModels.edit(container, listingId) }
    }

    private var currentListing: AdoptionListing? = null
    private var pets: List<Pet> = emptyList()
    private var selectedPetId: Long? = null
    private var speciesKey = Species.all.first().key
    private var genderKey = GENDER_UNKNOWN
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
        _binding = FragmentAdoptionEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.txtHeader.text = getString(
            if (listingId == 0L) R.string.adoption_create_title
            else R.string.adoption_edit_title
        )
        setupDropdowns()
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
            binding.actvPet.setAdapter(
                ArrayAdapter(
                    requireContext(),
                    android.R.layout.simple_list_item_1,
                    items.map { pet -> getString(R.string.adoption_pet_choice, pet.name) }
                )
            )
            selectedPetId?.let { id ->
                val index = items.indexOfFirst { it.id == id }
                if (index >= 0) {
                    binding.actvPet.setText(
                        getString(R.string.adoption_pet_choice, items[index].name),
                        false
                    )
                }
            }
        }
        collectFlow(viewModel.listing) { listing ->
            if (!initialized && listing != null) {
                initialized = true
                bindListing(listing)
            }
        }
        collectFlow(viewModel.loadError) { message ->
            if (message != null && !loadErrorHandled) {
                loadErrorHandled = true
                toast(getString(R.string.adoption_permission_denied))
                findNavController().navigateUp()
            }
        }
        collectFlow(viewModel.loaded) { loaded ->
            if (loaded && listingId > 0L && viewModel.listing.value == null &&
                viewModel.loadError.value == null
            ) {
                toast(getString(R.string.adoption_listing_not_found))
                findNavController().navigateUp()
            }
        }
    }

    private fun setupDropdowns() {
        val speciesLabels = Species.all.map { getString(it.labelRes) }
        binding.actvSpecies.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, speciesLabels)
        )
        binding.actvSpecies.setText(speciesLabels.first(), false)
        binding.actvSpecies.setOnItemClickListener { _, _, position, _ ->
            speciesKey = Species.all[position].key
        }

        val genderKeys = listOf("male", "female", GENDER_UNKNOWN)
        val genderLabels = listOf(
            getString(R.string.gender_male),
            getString(R.string.gender_female),
            getString(R.string.gender_unknown)
        )
        binding.actvGender.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, genderLabels)
        )
        binding.actvGender.setText(genderLabels.last(), false)
        binding.actvGender.setOnItemClickListener { _, _, position, _ ->
            genderKey = genderKeys[position]
        }

        binding.actvPet.setOnItemClickListener { _, _, position, _ ->
            pets.getOrNull(position)?.let(::fillFromPet)
        }
    }

    private fun fillFromPet(pet: Pet) {
        selectedPetId = pet.id
        binding.editPetName.setText(pet.name)
        binding.editBreed.setText(pet.breed)
        speciesKey = pet.species
        val speciesIndex = Species.all.indexOfFirst { it.key == speciesKey }.coerceAtLeast(0)
        binding.actvSpecies.setText(getString(Species.all[speciesIndex].labelRes), false)
        genderKey = pet.gender
        val genderIndex = listOf("male", "female", GENDER_UNKNOWN)
            .indexOf(genderKey)
            .coerceAtLeast(2)
        binding.actvGender.setText(
            listOf(
                getString(R.string.gender_male),
                getString(R.string.gender_female),
                getString(R.string.gender_unknown)
            )[genderIndex],
            false
        )
        if (!pet.photoUri.isNullOrBlank()) {
            imageUri = pet.photoUri
            showImage()
        }
    }

    private fun bindListing(listing: AdoptionListing) {
        currentListing = listing
        selectedPetId = listing.petId
        speciesKey = listing.species
        genderKey = listing.gender
        imageUri = listing.imageUri
        binding.editTitle.setText(listing.title)
        binding.editPetName.setText(listing.petName)
        binding.editBreed.setText(listing.breed)
        binding.editAgeMonths.setText(listing.ageMonths?.toString().orEmpty())
        binding.editDescription.setText(listing.description)
        binding.editReason.setText(listing.reason)
        binding.editRequirements.setText(listing.requirements)
        binding.editContactPhone.setText(listing.contactPhone)
        binding.editContactEmail.setText(listing.contactEmail)

        val speciesIndex = Species.all.indexOfFirst { it.key == listing.species }.coerceAtLeast(0)
        binding.actvSpecies.setText(getString(Species.all[speciesIndex].labelRes), false)
        val genderLabels = listOf(
            getString(R.string.gender_male),
            getString(R.string.gender_female),
            getString(R.string.gender_unknown)
        )
        val genderIndex = listOf("male", "female", GENDER_UNKNOWN)
            .indexOf(listing.gender)
            .coerceAtLeast(2)
        binding.actvGender.setText(genderLabels[genderIndex], false)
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
            java.io.File(selected)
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
        val title = binding.editTitle.text?.toString()?.trim().orEmpty()
        val petName = binding.editPetName.text?.toString()?.trim().orEmpty()
        val description = binding.editDescription.text?.toString()?.trim().orEmpty()
        if (title.isBlank()) {
            binding.inputTitle.error = getString(R.string.adoption_title_required)
            return
        }
        binding.inputTitle.error = null
        if (petName.isBlank()) {
            binding.inputPetName.error = getString(R.string.adoption_pet_name_required)
            return
        }
        binding.inputPetName.error = null
        if (description.isBlank()) {
            binding.inputDescription.error = getString(R.string.adoption_description_required)
            return
        }
        binding.inputDescription.error = null

        val ageText = binding.editAgeMonths.text?.toString()?.trim().orEmpty()
        val ageMonths = if (ageText.isBlank()) null else ageText.toIntOrNull()?.takeIf { it >= 0 }
        if (ageText.isNotBlank() && ageMonths == null) {
            binding.inputAgeMonths.error = getString(R.string.adoption_age_invalid)
            return
        }
        binding.inputAgeMonths.error = null

        val existing = currentListing
        val listing = AdoptionListing(
            id = existing?.id ?: 0L,
            petId = selectedPetId,
            creatorUserId = existing?.creatorUserId.orEmpty(),
            creatorName = existing?.creatorName.orEmpty(),
            title = title,
            petName = petName,
            species = speciesKey,
            breed = binding.editBreed.text?.toString()?.trim().orEmpty(),
            ageMonths = ageMonths,
            gender = genderKey,
            description = description,
            reason = binding.editReason.text?.toString()?.trim().orEmpty(),
            requirements = binding.editRequirements.text?.toString()?.trim().orEmpty(),
            contactPhone = binding.editContactPhone.text?.toString()?.trim().orEmpty(),
            contactEmail = binding.editContactEmail.text?.toString()?.trim().orEmpty(),
            imageUri = imageUri,
            status = existing?.status ?: AdoptionListing.STATUS_AVAILABLE,
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        binding.btnSave.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                viewModel.save(listing)
                toast(getString(R.string.adoption_listing_saved))
                findNavController().navigateUp()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                toast(getString(R.string.adoption_save_failed))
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
        private const val GENDER_UNKNOWN = "unknown"
    }
}
