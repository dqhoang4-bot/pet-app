package com.pethealth.passport.ui.meetup

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.databinding.FragmentMeetupListBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible

class MeetupListFragment : Fragment() {

    private var _binding: FragmentMeetupListBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MeetupListViewModel by viewModels {
        viewModelFactory { MeetupListViewModel(container.meetupRepository) }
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
        binding.fabCreateMeetup.setOnClickListener {
            findNavController().navigate(R.id.meetupCreateFragment)
        }

        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.meetups)
            binding.txtEmpty.visible(state.meetups.isEmpty())
            binding.recyclerMeetups.visible(state.meetups.isNotEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
