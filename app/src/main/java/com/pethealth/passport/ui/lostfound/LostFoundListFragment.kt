package com.pethealth.passport.ui.lostfound

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import com.google.android.material.chip.Chip
import com.pethealth.passport.R
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.databinding.FragmentLostFoundListBinding
import com.pethealth.passport.ui.common.collectFlow
import com.pethealth.passport.ui.common.container
import com.pethealth.passport.ui.common.viewModelFactory
import com.pethealth.passport.ui.common.visible

class LostFoundListFragment : Fragment() {
    private var _binding: FragmentLostFoundListBinding? = null
    private val binding get() = _binding!!

    private val showingMyReports by lazy {
        arguments?.getBoolean(ARG_MY_REPORTS) == true
    }

    private val viewModel: LostFoundListViewModel by viewModels {
        viewModelFactory { LostFoundViewModels.list(container, showingMyReports) }
    }

    private val adapter = LostFoundReportAdapter { report ->
        navigateLostFound(
            DESTINATION_DETAIL,
            bundleOf(ARG_REPORT_ID to report.id)
        )
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentLostFoundListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.recyclerReports.adapter = adapter
        binding.chipKind.isSingleSelection = true
        binding.chipKind.isSelectionRequired = true
        binding.chipStatus.isSingleSelection = true
        binding.chipStatus.isSelectionRequired = true
        buildFilters()
        binding.fabCreate.setOnClickListener { showCreateKindPicker() }

        collectFlow(viewModel.state) { state ->
            adapter.submitList(state.reports)
            binding.txtEmpty.visible(state.reports.isEmpty())
            binding.recyclerReports.visible(state.reports.isNotEmpty())
            binding.fabCreate.visible(!showingMyReports)
        }
    }

    private fun buildFilters() {
        addChip(binding.chipKind, getString(R.string.lost_found_filter_all), null, true)
        addChip(
            binding.chipKind,
            getString(R.string.lost_found_kind_lost),
            LostFoundReport.KIND_LOST
        )
        addChip(
            binding.chipKind,
            getString(R.string.lost_found_kind_found),
            LostFoundReport.KIND_FOUND
        )
        binding.chipKind.setOnCheckedStateChangeListener { group, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            viewModel.setKindFilter(group.findViewById<Chip>(checkedId).tag as? String)
        }

        addChip(binding.chipStatus, getString(R.string.lost_found_filter_all), null, true)
        addChip(
            binding.chipStatus,
            getString(R.string.lost_found_status_active),
            LostFoundReport.STATUS_ACTIVE
        )
        addChip(
            binding.chipStatus,
            getString(R.string.lost_found_status_reunited),
            LostFoundReport.STATUS_REUNITED
        )
        addChip(
            binding.chipStatus,
            getString(R.string.lost_found_status_closed),
            LostFoundReport.STATUS_CLOSED
        )
        binding.chipStatus.setOnCheckedStateChangeListener { group, checkedIds ->
            val checkedId = checkedIds.firstOrNull() ?: return@setOnCheckedStateChangeListener
            viewModel.setStatusFilter(group.findViewById<Chip>(checkedId).tag as? String)
        }
    }

    private fun addChip(
        group: com.google.android.material.chip.ChipGroup,
        label: String,
        value: String?,
        checked: Boolean = false
    ) {
        group.addView(
            Chip(requireContext()).apply {
                text = label
                isCheckable = true
                tag = value
                isChecked = checked
            }
        )
    }

    private fun showCreateKindPicker() {
        val labels = arrayOf(
            getString(R.string.lost_found_kind_lost),
            getString(R.string.lost_found_kind_found)
        )
        val kinds = arrayOf(LostFoundReport.KIND_LOST, LostFoundReport.KIND_FOUND)
        AlertDialog.Builder(requireContext())
            .setTitle(R.string.lost_found_create_title)
            .setItems(labels) { _, index ->
                navigateLostFound(
                    DESTINATION_EDIT,
                    bundleOf(
                        ARG_REPORT_ID to 0L,
                        ARG_INITIAL_KIND to kinds[index]
                    )
                )
            }
            .setNegativeButton(R.string.common_cancel, null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val ARG_REPORT_ID = "reportId"
        const val ARG_INITIAL_KIND = "initialKind"
        const val ARG_MY_REPORTS = "myReports"
        const val DESTINATION_LIST = "lostFoundListFragment"
        const val DESTINATION_DETAIL = "lostFoundDetailFragment"
        const val DESTINATION_EDIT = "lostFoundEditFragment"
    }
}
