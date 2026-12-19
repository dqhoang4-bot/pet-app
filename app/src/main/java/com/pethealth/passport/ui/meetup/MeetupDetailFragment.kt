package com.pethealth.passport.ui.meetup

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.data.local.entity.MeetupInterest
import com.pethealth.passport.databinding.FragmentMeetupDetailBinding
import com.pethealth.passport.ui.common.ImageStripAdapter
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.eventTypeLabel
import com.pethealth.passport.ui.common.featureMessage
import com.pethealth.passport.ui.common.meetupActivityLabel
import com.pethealth.passport.ui.common.meetupStatusColors
import com.pethealth.passport.ui.common.meetupStatusLabel
import com.pethealth.passport.ui.common.speciesLabel
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import com.pethealth.passport.util.Dates
import kotlinx.coroutines.launch

class MeetupDetailFragment : Fragment() {

    private var _binding: FragmentMeetupDetailBinding? = null
    private val binding get() = _binding!!
    private val meetupId: Long by lazy { requireArguments().getLong("meetupId") }

    private val viewModel: MeetupDetailViewModel by viewModels {
        viewModelFactory {
            MeetupDetailViewModel(
                meetupId,
                container.meetupRepository,
                container.petRepository
            )
        }
    }

    private val imagesAdapter = ImageStripAdapter()
    private var petIds: List<Long> = emptyList()
    private var selectedPetId: Long? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMeetupDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerMeetupImages.adapter = imagesAdapter
        // Legacy join-request UI is retired; the table stays intact in Room.
        binding.containerJoin.visible(false)
        binding.containerMyRequest.visible(false)
        binding.txtRequestsTitle.visible(false)
        binding.txtNoRequests.visible(false)
        binding.recyclerRequests.visible(false)

        binding.btnAttend.setOnClickListener {
            toggleInterest(MeetupInterest.STATUS_ATTENDING)
        }
        binding.btnInterested.setOnClickListener {
            toggleInterest(MeetupInterest.STATUS_INTERESTED)
        }
        binding.btnCancelMeetup.setOnClickListener { confirmCancelMeetup() }

        collectFlow(viewModel.state) { state ->
            val meetup = state.meetup ?: return@collectFlow
            bindMeetup(meetup, state)
            bindPets(state)
            bindActions(meetup, state)
        }
    }

    private fun bindMeetup(meetup: Meetup, state: MeetupDetailUiState) {
        val context = requireContext()
        val (bg, fg) = meetupStatusColors(context, meetup.status)
        binding.txtTitle.text = meetup.title
        binding.txtStatus.text = meetupStatusLabel(context, meetup.status)
        binding.txtStatus.backgroundTintList = ColorStateList.valueOf(bg)
        binding.txtStatus.setTextColor(fg)

        val host = state.hostPet
        binding.txtHostPet.text = if (host != null) {
            getString(
                R.string.meetup_host_pet_value,
                host.name,
                host.speciesLabel(context)
            )
        } else {
            ""
        }
        binding.txtPlace.text = meetup.placeName
        binding.txtStart.text = Dates.format(meetup.startAt, "HH:mm dd/MM/yyyy")
        binding.txtEnd.visible(meetup.endAt != null)
        if (meetup.endAt != null) {
            binding.txtEnd.text = Dates.format(meetup.endAt, "HH:mm dd/MM/yyyy")
        }
        binding.txtDescription.text = meetup.description
        binding.txtDescription.visible(meetup.description.isNotBlank())
        binding.txtParticipants.text = getString(
            R.string.meetup_participants_unlimited,
            state.attendingCount
        )
        val allPetNames = (state.attendingPetNames + state.legacyAttendingPetNames)
            .filter { it.isNotBlank() }
            .distinct()
        binding.txtAttendingPets.text = if (allPetNames.isNotEmpty()) {
            getString(R.string.meetup_attending_pets, allPetNames.joinToString(", "))
        } else {
            getString(R.string.meetup_no_attending_pets)
        }
        binding.txtActivity.text = listOf(
            getString(R.string.meetup_event_type) + ": " + eventTypeLabel(context, meetup.eventType),
            getString(R.string.meetup_activity) + ": " + meetupActivityLabel(context, meetup.activity)
        ).joinToString(" • ")

        val uris = state.images.map { it.imageUri }
        binding.recyclerMeetupImages.visible(uris.isNotEmpty())
        imagesAdapter.submitList(uris)
    }

    private fun bindPets(state: MeetupDetailUiState) {
        val closed = state.meetup?.let {
            it.status == Meetup.STATUS_CANCELLED || it.status == Meetup.STATUS_COMPLETED
        } ?: false
        if (closed) {
            binding.inputInterestPet.visible(false)
            return
        }
        val ids = state.pets.map { it.id }
        if (ids == petIds) return
        petIds = ids
        val labels = mutableListOf(getString(R.string.community_no_pet_attached))
        labels.addAll(
            state.pets.map { "${it.name} (${it.speciesLabel(requireContext())})" }
        )
        binding.actvInterestPet.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        if (selectedPetId == null || selectedPetId !in ids) {
            selectedPetId = null
            binding.actvInterestPet.setText(labels.first(), false)
        }
        binding.actvInterestPet.setOnItemClickListener { _, _, position, _ ->
            selectedPetId = if (position == 0) null else petIds.getOrNull(position - 1)
        }
        binding.inputInterestPet.visible(true)
    }

    private fun bindActions(meetup: Meetup, state: MeetupDetailUiState) {
        val isOwner = meetup.ownerId == state.currentUserId
        val status = meetup.status
        val canCancelMeetup = isOwner && (status == Meetup.STATUS_OPEN || status == Meetup.STATUS_FULL)
        binding.btnCancelMeetup.visible(canCancelMeetup)

        val closed = status == Meetup.STATUS_CANCELLED || status == Meetup.STATUS_COMPLETED
        val myStatus = state.myInterest?.status
        binding.txtInterestSummary.text = getString(
            R.string.meetup_interest_summary,
            state.attendingCount,
            state.interestedCount
        )
        binding.btnAttend.isEnabled = !closed
        binding.btnInterested.isEnabled = !closed
        binding.btnAttend.text = getString(
            if (myStatus == MeetupInterest.STATUS_ATTENDING) {
                R.string.meetup_attend_cancel
            } else {
                R.string.meetup_attend
            }
        )
        binding.btnInterested.text = getString(
            if (myStatus == MeetupInterest.STATUS_INTERESTED) {
                R.string.meetup_interested_cancel
            } else {
                R.string.meetup_interested
            }
        )
    }

    private fun toggleInterest(status: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.toggleInterest(status, selectedPetId)
                .onFailure { toast(it.featureMessage(requireContext())) }
        }
    }

    private fun confirmCancelMeetup() {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.meetup_cancel)
            .setMessage(R.string.meetup_cancel_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_confirm) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.cancelMeetup()
                        .onSuccess { toast(getString(R.string.meetup_cancelled)) }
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
