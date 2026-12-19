package com.pethealth.passport.ui.journey

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.PetMemory
import com.pethealth.passport.data.local.model.PetMemoryWithImages
import com.pethealth.passport.databinding.FragmentMemoryEditBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.featureMessage
import com.pethealth.passport.ui.common.memoryCategoryLabel
import com.pethealth.passport.ui.common.memoryCategoryLabels
import com.pethealth.passport.ui.common.memoryPrivacyLabel
import com.pethealth.passport.ui.common.memoryPrivacyLabels
import com.pethealth.passport.ui.common.pickDate
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import com.pethealth.passport.util.Dates
import kotlinx.coroutines.launch

class MemoryEditFragment : Fragment() {

    private var _binding: FragmentMemoryEditBinding? = null
    private val binding get() = _binding!!
    private val petId: Long by lazy { requireArguments().getLong("petId") }
    private val memoryId: Long by lazy { requireArguments().getLong("memoryId") }

    private val viewModel: MemoryEditViewModel by viewModels {
        viewModelFactory {
            MemoryEditViewModel(petId, memoryId, container.journeyRepository)
        }
    }

    private val imageUris: MutableList<String> = mutableListOf()

    private val imageAdapter: MemoryImageAdapter = MemoryImageAdapter { uri ->
        imageUris.remove(uri)
        imageAdapter.submitList(imageUris.toList())
        binding.txtNoImages.visible(imageUris.isEmpty())
    }
    private var categoryKey = PetMemory.CATEGORY_MILESTONE
    private var privacyKey = PetMemory.PRIVACY_PRIVATE
    private var occurredAt = Dates.startOfDay(System.currentTimeMillis())
    private var initialized = false

    private var categoryLabels: List<String> = emptyList()
    private var privacyLabels: List<String> = emptyList()

    private val pickImages = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (!uris.isNullOrEmpty()) {
            uris.forEach { uri ->
                val value = uri.toString()
                if (value !in imageUris) imageUris.add(value)
            }
            imageAdapter.submitList(imageUris.toList())
            binding.txtNoImages.visible(imageUris.isEmpty())
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMemoryEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        categoryLabels = memoryCategoryLabels(requireContext())
        privacyLabels = memoryPrivacyLabels(requireContext())

        binding.actvCategory.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, categoryLabels)
        )
        binding.actvCategory.setText(categoryLabels.first(), false)
        binding.actvCategory.setOnItemClickListener { _, _, position, _ ->
            categoryKey = PetMemory.CATEGORIES[position]
        }

        binding.actvPrivacy.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, privacyLabels)
        )
        binding.actvPrivacy.setText(privacyLabels.first(), false)
        binding.actvPrivacy.setOnItemClickListener { _, _, position, _ ->
            privacyKey = PetMemory.PRIVACIES[position]
        }

        binding.editDate.setText(Dates.format(occurredAt))
        binding.editDate.setOnClickListener {
            pickDate(occurredAt) { picked ->
                occurredAt = picked
                binding.editDate.setText(Dates.format(picked))
            }
        }

        binding.recyclerImages.adapter = imageAdapter
        binding.btnAddImage.setOnClickListener { pickImages.launch("image/*") }
        binding.btnSave.setOnClickListener { save() }
        binding.btnDelete.setOnClickListener { confirmDelete() }

        binding.btnDelete.visible(memoryId > 0L)

        collectFlow(viewModel.memory) { entry ->
            if (!initialized && entry != null) {
                initialized = true
                bindMemory(entry)
            }
        }
    }

    private fun bindMemory(entry: PetMemoryWithImages) {
        val memory = entry.memory
        binding.editTitle.setText(memory.title)
        binding.editDescription.setText(memory.description)
        categoryKey = memory.category
        val categoryIndex = PetMemory.CATEGORIES.indexOf(memory.category).coerceAtLeast(0)
        binding.actvCategory.setText(categoryLabels[categoryIndex], false)
        privacyKey = memory.privacy
        val privacyIndex = PetMemory.PRIVACIES.indexOf(memory.privacy).coerceAtLeast(0)
        binding.actvPrivacy.setText(privacyLabels[privacyIndex], false)
        occurredAt = memory.occurredAt
        binding.editDate.setText(Dates.format(memory.occurredAt))
        imageUris.clear()
        imageUris.addAll(entry.images.sortedBy { it.position }.map { it.imageUri })
        imageAdapter.submitList(imageUris.toList())
        binding.txtNoImages.visible(imageUris.isEmpty())
    }

    private fun save() {
        val title = binding.editTitle.text?.toString()?.trim().orEmpty()
        if (title.isBlank()) {
            binding.inputTitle.error = getString(R.string.memory_title_required)
            return
        }
        binding.inputTitle.error = null
        val description = binding.editDescription.text?.toString()?.trim().orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.save(
                title = title,
                description = description,
                category = categoryKey,
                occurredAt = occurredAt,
                privacy = privacyKey,
                imageUris = imageUris.toList()
            ).onSuccess {
                toast(getString(R.string.memory_saved))
                findNavController().navigateUp()
            }.onFailure {
                toast(it.featureMessage(requireContext()))
            }
        }
    }

    private fun confirmDelete() {
        if (memoryId <= 0L) return
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.memory_delete)
            .setMessage(R.string.memory_delete_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.delete()
                        .onSuccess {
                            toast(getString(R.string.memory_deleted))
                            findNavController().navigateUp()
                        }
                        .onFailure { toast(it.featureMessage(requireContext())) }
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
