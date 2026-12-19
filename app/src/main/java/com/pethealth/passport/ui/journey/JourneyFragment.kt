package com.pethealth.passport.ui.journey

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
import com.pethealth.passport.R
import com.pethealth.passport.databinding.FragmentJourneyBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.featureMessage
import com.pethealth.passport.ui.common.toast
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible
import kotlinx.coroutines.launch

class JourneyFragment : Fragment() {

    private var _binding: FragmentJourneyBinding? = null
    private val binding get() = _binding!!
    private val petId: Long by lazy { requireArguments().getLong("petId") }

    private val viewModel: JourneyViewModel by viewModels {
        viewModelFactory {
            JourneyViewModel(petId, container.petRepository, container.journeyRepository)
        }
    }

    private val adapter by lazy {
        MemoryAdapter(
            onEdit = { item ->
                findNavController().navigate(
                    R.id.memoryEditFragment,
                    bundleOf("petId" to petId, "memoryId" to item.memory.id)
                )
            },
            onShare = { item -> confirmShare(item.memory.id) },
            onDelete = { item -> confirmDelete(item.memory.id) }
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentJourneyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerMemories.adapter = adapter
        binding.fabAddMemory.setOnClickListener {
            findNavController().navigate(
                R.id.memoryEditFragment,
                bundleOf("petId" to petId, "memoryId" to 0L)
            )
        }

        collectFlow(viewModel.state) { state ->
            adapter.currentUserId = state.currentUserId
            adapter.submitList(state.memories)
            binding.txtPetName.text = getString(R.string.journey_subtitle, state.petName)
            binding.txtEmpty.visible(state.memories.isEmpty())
            binding.recyclerMemories.visible(state.memories.isNotEmpty())
        }
    }

    private fun confirmShare(memoryId: Long) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.memory_share)
            .setMessage(R.string.memory_share_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_confirm) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.shareMemory(memoryId)
                        .onSuccess { toast(getString(R.string.memory_shared)) }
                        .onFailure { toast(it.featureMessage(requireContext())) }
                }
            }
            .show()
    }

    private fun confirmDelete(memoryId: Long) {
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.memory_delete)
            .setMessage(R.string.memory_delete_confirm)
            .setNegativeButton(R.string.common_cancel, null)
            .setPositiveButton(R.string.common_delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    viewModel.deleteMemory(memoryId)
                        .onSuccess { toast(getString(R.string.memory_deleted)) }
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
