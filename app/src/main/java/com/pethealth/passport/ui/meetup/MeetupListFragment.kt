package com.pethealth.passport.ui.meetup

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.chip.Chip
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Meetup
import com.pethealth.passport.databinding.FragmentMeetupListBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.eventTypeLabel
import com.pethealth.passport.ui.common.featureMessage
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class MeetupListFragment : Fragment() {

    private var _binding: FragmentMeetupListBinding? = null
    private val binding get() = _binding!!

    private val mode by lazy {
        MeetupListMode.fromKey(arguments?.getString(ARG_MODE))
    }

    private val viewModel: MeetupListViewModel by viewModels {
        viewModelFactory {
            MeetupListViewModel(container.meetupRepository, container.petRepository, mode)
        }
    }

    private val adapter = MeetupAdapter { item ->
        findNavController().navigate(
            R.id.meetupDetailFragment,
            bundleOf("meetupId" to item.meetup.id)
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMeetupListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerMeetups.adapter = adapter
        buildEventTypeChips()
        binding.fabCreateMeetup.setOnClickListener {
            findNavController().navigate(R.id.meetupCreateFragment)
        }
        binding.btnQuickMeetup.setOnClickListener { showQuickMeetupPicker() }

        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.meetups)
            binding.txtEmpty.visible(state.meetups.isEmpty())
            binding.recyclerMeetups.visible(state.meetups.isNotEmpty())
            binding.fabCreateMeetup.visible(state.mode != MeetupListMode.MY_PARTICIPATION)
            binding.btnQuickMeetup.visible(state.mode == MeetupListMode.DISCOVERY)
        }
    }

    private fun showQuickMeetupPicker() {
        QuickMeetupDialogFragment().show(childFragmentManager, QuickMeetupDialogFragment.TAG)
    }

    private fun buildEventTypeChips() {
        val options = listOf<Pair<String?, Int>>(
            null to R.string.community_all
        ) + Meetup.EVENT_TYPES.map { type ->
            type to when (type) {
                Meetup.EVENT_TYPE_WORKSHOP -> R.string.event_type_workshop
                Meetup.EVENT_TYPE_COMPETITION -> R.string.event_type_competition
                Meetup.EVENT_TYPE_GATHERING -> R.string.event_type_gathering
                Meetup.EVENT_TYPE_OTHER -> R.string.event_type_other
                else -> R.string.event_type_meetup
            }
        }
        options.forEachIndexed { index, (type, labelRes) ->
            val chip = Chip(requireContext()).apply {
                text = if (type == null) getString(labelRes) else eventTypeLabel(requireContext(), type)
                isCheckable = true
                isChecked = index == 0
                tag = type
                setOnClickListener { viewModel.setEventTypeFilter(type) }
            }
            binding.chipEventType.addView(chip)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_MODE = "eventMode"
    }
}
