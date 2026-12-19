package com.pethealth.passport.ui.notification

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.Notification
import com.pethealth.passport.databinding.FragmentNotificationBinding
import com.pethealth.passport.databinding.ItemNotificationBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.relativeTime
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class NotificationFragment : Fragment() {

    private var _binding: FragmentNotificationBinding? = null
    private val binding get() = _binding!!

    private val viewModel: NotificationViewModel by viewModels {
        viewModelFactory { NotificationViewModel(container.notificationRepository) }
    }

    private val adapter = NotificationAdapter { notification ->
        viewLifecycleOwner.lifecycleScope.launch {
            if (!notification.read) viewModel.markRead(notification.id)
            when (notification.targetType) {
                Notification.TARGET_POST -> findNavController().navigate(
                    R.id.postDetailFragment,
                    bundleOf("postId" to notification.targetId)
                )
                Notification.TARGET_MEETUP -> findNavController().navigate(
                    R.id.meetupDetailFragment,
                    bundleOf("meetupId" to notification.targetId)
                )
                Notification.TARGET_COMMENT -> {
                    val postId = notification.targetId
                    findNavController().navigate(
                        R.id.postDetailFragment,
                        bundleOf("postId" to postId)
                    )
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentNotificationBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerNotifications.adapter = adapter
        binding.btnMarkAll.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                viewModel.markAllRead()
                toast(getString(R.string.notifications_marked_all_read))
            }
        }
        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.notifications)
            binding.txtEmpty.visible(state.notifications.isEmpty())
            binding.btnMarkAll.visible(state.unreadCount > 0)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

private class NotificationAdapter(
    private val onClick: (Notification) -> Unit
) : ListAdapter<Notification, NotificationAdapter.VH>(DIFF) {

    inner class VH(val binding: ItemNotificationBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemNotificationBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = getItem(position)
        with(holder.binding) {
            txtDot.visible(!item.read)
            txtMessage.text = item.message
            txtMeta.text = relativeTime(root.context, item.createdAt)
            root.setOnClickListener { onClick(item) }
        }
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Notification>() {
            override fun areItemsTheSame(a: Notification, b: Notification) = a.id == b.id
            override fun areContentsTheSame(a: Notification, b: Notification) = a == b
        }
    }
}
