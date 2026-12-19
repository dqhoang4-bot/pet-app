package com.pethealth.passport.ui.meetup

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.model.Species
import com.pethealth.passport.databinding.DialogQuickMeetupBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.featureMessage
import com.pethealth.passport.ui.common.meetupActivityLabels
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.util.Dates
import kotlinx.coroutines.launch

class QuickMeetupDialogFragment : BottomSheetDialogFragment() {

    private var _binding: DialogQuickMeetupBinding? = null
    private val binding get() = _binding!!

    private val viewModel: QuickMeetupViewModel by viewModels {
        viewModelFactory {
            QuickMeetupViewModel(container.meetupRepository, container.petRepository)
        }
    }

    private var activityKey = Meetup.ACTIVITY_WALK
    private var pets: List<Pet> = emptyList()
    private var petIds: List<Long> = emptyList()
    private var selectedPetId: Long = 0L
    private var startOptions: List<Long> = emptyList()
    private var selectedStartAt: Long = 0L

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = DialogQuickMeetupBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val labels = meetupActivityLabels(requireContext())
        binding.actvQuickActivity.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        binding.actvQuickActivity.setText(labels[0], false)
        binding.actvQuickActivity.setOnItemClickListener { _, _, position, _ ->
            activityKey = Meetup.ACTIVITIES[position]
        }
        binding.editQuickTitle.setText(getString(R.string.quick_meetup_walk))
        binding.editQuickPlace.setText(getString(R.string.quick_meetup_place))
        binding.actvQuickPet.setOnItemClickListener { _, _, position, _ ->
            selectedPetId = petIds.getOrElse(position) { 0L }
        }
        buildTimeOptions()
        binding.btnQuickCreate.setOnClickListener { submit() }
        collectFlow(viewModel.pets) { items ->
            pets = items
            bindPets()
        }
    }

    private fun buildTimeOptions() {
        startOptions = QuickMeetupViewModel.quickStartOptions()
        selectedStartAt = startOptions.firstOrNull() ?: System.currentTimeMillis()
        val labels = startOptions.map { Dates.format(it, "HH:mm dd/MM") }
        labels.forEachIndexed { index, label ->
            val chip = Chip(requireContext()).apply {
                text = label
                isCheckable = true
                isChecked = index == 0
            }
            binding.chipQuickTime.addView(chip)
            chip.setOnClickListener {
                selectedStartAt = startOptions[index]
                binding.chipQuickTime.check(chip.id)
            }
        }
    }

    private fun bindPets() {
        val labels = pets.map { "${it.name} (${getString(Species.option(it.species).labelRes)})" }
        petIds = pets.map { it.id }
        binding.actvQuickPet.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        if (pets.isEmpty()) {
            selectedPetId = 0L
            binding.actvQuickPet.setText("", false)
            binding.btnQuickCreate.isEnabled = false
        } else {
            if (selectedPetId !in petIds) selectedPetId = petIds.first()
            val index = petIds.indexOf(selectedPetId).coerceAtLeast(0)
            binding.actvQuickPet.setText(labels[index], false)
            binding.btnQuickCreate.isEnabled = true
        }
    }

    private fun submit() {
        val title = binding.editQuickTitle.text?.toString()?.trim().orEmpty()
        if (title.isBlank()) {
            binding.inputQuickTitle.error = getString(R.string.meetup_name_required)
            return
        }
        binding.inputQuickTitle.error = null
        val place = binding.editQuickPlace.text?.toString()?.trim().orEmpty()
        if (place.isBlank()) {
            binding.inputQuickPlace.error = getString(R.string.meetup_place_required)
            return
        }
        binding.inputQuickPlace.error = null
        if (selectedPetId == 0L) {
            toast(getString(R.string.meetup_no_pets))
            return
        }
        binding.btnQuickCreate.isEnabled = false
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.create(
                hostPetId = selectedPetId,
                title = title,
                place = place,
                activity = activityKey,
                startAt = selectedStartAt
            ).onSuccess {
                toast(getString(R.string.quick_meetup_created))
                dismiss()
            }.onFailure {
                toast(it.featureMessage(requireContext()))
                _binding?.btnQuickCreate?.isEnabled = true
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "quick_meetup_dialog"
    }
}
