package com.pethealth.passport.ui.meetup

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
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.databinding.FragmentMeetupCreateBinding
import com.pethealth.passport.ui.common.ImageStripAdapter
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.eventTypeLabels
import com.pethealth.passport.ui.common.featureMessage
import com.pethealth.passport.ui.common.meetupActivityLabels
import com.pethealth.passport.ui.common.pickDate
import com.pethealth.passport.ui.common.speciesLabel
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import com.pethealth.passport.util.Dates
import kotlinx.coroutines.launch
import java.util.Calendar

class MeetupCreateFragment : Fragment() {

    private var _binding: FragmentMeetupCreateBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MeetupCreateViewModel by viewModels {
        viewModelFactory {
            MeetupCreateViewModel(container.meetupRepository, container.petRepository)
        }
    }

    private var activityKey = Meetup.DEFAULT_ACTIVITY
    private var eventTypeKey = Meetup.EVENT_TYPE_MEETUP
    private var petIds: List<Long> = emptyList()
    private var selectedPetId: Long = 0L
    private var startAt: Long = 0L
    private var endAt: Long? = null

    private val selectedImages = mutableListOf<String>()
    private val imagesAdapter = ImageStripAdapter { uri ->
        selectedImages.remove(uri)
        renderImages()
    }

    private val pickImages = registerForActivityResult(
        ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        val remaining = (MAX_IMAGES - selectedImages.size).coerceAtLeast(0)
        uris.take(remaining).forEach { uri ->
            val value = uri.toString()
            if (value !in selectedImages) selectedImages.add(value)
        }
        renderImages()
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMeetupCreateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerCreateImages.adapter = imagesAdapter
        val typeLabels = eventTypeLabels(requireContext())
        binding.actvEventType.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, typeLabels)
        )
        val initialEventTypeIndex = Meetup.EVENT_TYPES.indexOf(eventTypeKey).coerceAtLeast(0)
        binding.actvEventType.setText(typeLabels[initialEventTypeIndex], false)
        binding.actvEventType.setOnItemClickListener { _, _, position, _ ->
            eventTypeKey = Meetup.EVENT_TYPES[position]
        }
        val activityLabels = meetupActivityLabels(requireContext())
        binding.actvActivity.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, activityLabels)
        )
        val initialActivityIndex = Meetup.ACTIVITIES.indexOf(activityKey).coerceAtLeast(0)
        binding.actvActivity.setText(activityLabels[initialActivityIndex], false)
        binding.actvActivity.setOnItemClickListener { _, _, position, _ ->
            activityKey = Meetup.ACTIVITIES[position]
        }

        binding.editStart.setOnClickListener {
            pickDateTime(startAt.takeIf { it > 0L }) { picked ->
                startAt = picked
                binding.editStart.setText(formatDateTime(picked))
            }
        }

        binding.chkHasEnd.setOnCheckedChangeListener { _, checked ->
            binding.editEnd.isEnabled = checked
            if (!checked) {
                endAt = null
                binding.editEnd.setText("")
            }
        }
        binding.editEnd.isEnabled = false
        binding.editEnd.setOnClickListener {
            if (binding.chkHasEnd.isChecked) {
                pickDateTime(endAt ?: startAt.takeIf { it > 0L }) { picked ->
                    endAt = picked
                    binding.editEnd.setText(formatDateTime(picked))
                }
            }
        }

        binding.actvPet.setOnItemClickListener { _, _, position, _ ->
            selectedPetId = petIds.getOrElse(position) { 0L }
        }
        binding.btnPickImages.setOnClickListener { pickImages.launch("image/*") }
        binding.btnCreate.setOnClickListener { save() }

        collectFlow(viewModel.pets) { pets ->
            petIds = pets.map { it.id }
            val labels = pets.map { "${it.name} (${it.speciesLabel(requireContext())})" }
            binding.actvPet.setAdapter(
                ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
            )
            if (pets.isEmpty()) {
                selectedPetId = 0L
                binding.actvPet.setText("", false)
                binding.actvPet.isEnabled = false
                binding.txtNoPets.visible(true)
                binding.btnCreate.isEnabled = false
            } else {
                if (selectedPetId !in petIds) selectedPetId = petIds.first()
                val index = petIds.indexOf(selectedPetId).coerceAtLeast(0)
                binding.actvPet.setText(labels[index], false)
                binding.actvPet.isEnabled = true
                binding.txtNoPets.visible(false)
                binding.btnCreate.isEnabled = true
            }
        }
    }

    private fun renderImages() {
        imagesAdapter.submitList(selectedImages.toList())
        binding.recyclerCreateImages.visible(selectedImages.isNotEmpty())
    }

    private fun pickDateTime(initial: Long?, onPicked: (Long) -> Unit) {
        val base = initial ?: System.currentTimeMillis()
        pickDate(base) { date ->
            val initialCal = Calendar.getInstance().apply { timeInMillis = date }
            val picker = MaterialTimePicker.Builder()
                .setTimeFormat(TimeFormat.CLOCK_24H)
                .setHour(initialCal.get(Calendar.HOUR_OF_DAY))
                .setMinute(initialCal.get(Calendar.MINUTE))
                .setTitleText(R.string.meetup_pick_time)
                .build()
            picker.addOnPositiveButtonClickListener {
                val pickedCal = Calendar.getInstance().apply {
                    timeInMillis = date
                    set(Calendar.HOUR_OF_DAY, picker.hour)
                    set(Calendar.MINUTE, picker.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onPicked(pickedCal.timeInMillis)
            }
            picker.show(parentFragmentManager, "meetup_time_picker")
        }
    }

    private fun formatDateTime(millis: Long): String = Dates.format(millis, "HH:mm dd/MM/yyyy")

    private fun save() {
        val title = binding.editTitle.text?.toString()?.trim().orEmpty()
        if (title.isBlank()) {
            binding.inputTitle.error = getString(R.string.meetup_name_required)
            return
        }
        binding.inputTitle.error = null
        val place = binding.editPlace.text?.toString()?.trim().orEmpty()
        if (place.isBlank()) {
            binding.inputPlace.error = getString(R.string.meetup_place_required)
            return
        }
        binding.inputPlace.error = null
        if (selectedPetId == 0L) {
            toast(getString(R.string.meetup_no_pets))
            return
        }
        if (startAt <= 0L) {
            toast(getString(R.string.meetup_time_invalid))
            return
        }
        val description = binding.editDescription.text?.toString()?.trim().orEmpty()
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.createMeetup(
                hostPetId = selectedPetId,
                title = title,
                description = description,
                activity = activityKey,
                placeName = place,
                startAt = startAt,
                endAt = if (binding.chkHasEnd.isChecked) endAt else null,
                maxParticipants = null,
                imageUris = selectedImages.toList(),
                eventType = eventTypeKey
            ).onSuccess {
                toast(getString(R.string.meetup_saved))
                findNavController().navigateUp()
            }.onFailure { toast(it.featureMessage(requireContext())) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val MAX_IMAGES = 10
    }
}
