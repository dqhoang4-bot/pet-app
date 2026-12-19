package com.pethealth.passport.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.databinding.FragmentProfileBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ProfileViewModel by viewModels {
        viewModelFactory {
            ProfileViewModel(
                container.settings,
                container.communityRepository,
                container.meetupRepository
            )
        }
    }

    private val adapter = ProfilePostAdapter { post ->
        findNavController().navigate(
            R.id.postDetailFragment,
            bundleOf("postId" to post.id)
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerMyPosts.adapter = adapter
        collectFlow(viewModel.state) { state ->
            binding.txtOwnerName.text = state.ownerName
            binding.txtUserId.text = getString(R.string.profile_user_id, state.userId)
            binding.txtStats.text = getString(
                R.string.profile_stats,
                state.myPosts.size,
                state.bookmarkCount,
                state.attendingMeetups
            )
            adapter.submitList(state.myPosts)
            binding.txtNoPosts.visible(state.myPosts.isEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
