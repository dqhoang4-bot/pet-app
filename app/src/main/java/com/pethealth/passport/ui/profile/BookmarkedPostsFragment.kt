package com.pethealth.passport.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.fragment.findNavController
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.data.repository.CommunityRepository
import com.pethealth.passport.databinding.FragmentBookmarkedPostsBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class BookmarkedPostsViewModel(
    communityRepository: CommunityRepository
) : ViewModel() {
    val posts: StateFlow<List<Post>> = communityRepository.bookmarkedPosts.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )
}

class BookmarkedPostsFragment : Fragment() {

    private var _binding: FragmentBookmarkedPostsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: BookmarkedPostsViewModel by viewModels {
        viewModelFactory { BookmarkedPostsViewModel(container.communityRepository) }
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
        _binding = FragmentBookmarkedPostsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerPosts.adapter = adapter
        collectFlow(viewModel.posts) { posts ->
            adapter.submitList(posts)
            binding.txtEmpty.visible(posts.isEmpty())
            binding.recyclerPosts.visible(posts.isNotEmpty())
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
