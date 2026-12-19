package com.pethealth.passport.ui.profile

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Post
import com.pethealth.passport.databinding.FragmentProfileBinding
import com.pethealth.passport.databinding.ItemProfilePostBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.relativeTime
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

private class ProfilePostAdapter(
    private val onClick: (Post) -> Unit
) : ListAdapter<Post, ProfilePostAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemProfilePostBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemProfilePostBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val post = getItem(position)
        with(holder.binding) {
            txtContent.text = post.content
            txtMeta.text = listOfNotNull(
                post.petName.takeIf { it.isNotBlank() },
                relativeTime(root.context, post.createdAt),
                if (post.visibility == Post.VISIBILITY_PRIVATE) {
                    root.context.getString(R.string.community_private)
                } else {
                    null
                }
            ).joinToString(" • ")
            root.setOnClickListener { onClick(post) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Post>() {
            override fun areItemsTheSame(a: Post, b: Post) = a.id == b.id
            override fun areContentsTheSame(a: Post, b: Post) = a == b
        }
    }
}
