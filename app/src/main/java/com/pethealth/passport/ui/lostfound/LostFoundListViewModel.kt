package com.pethealth.passport.ui.lostfound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.repository.LostFoundRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class LostFoundListUiState(
    val reports: List<LostFoundReport> = emptyList(),
    val kindFilter: String? = null,
    val statusFilter: String? = null
)

class LostFoundListViewModel(
    lostFoundRepository: LostFoundRepository,
    myReports: Boolean = false
) : ViewModel() {
    private val kindFilter = MutableStateFlow<String?>(null)
    private val statusFilter = MutableStateFlow<String?>(null)

    val state: StateFlow<LostFoundListUiState> = combine(
        if (myReports) lostFoundRepository.observeMyReports()
        else lostFoundRepository.observeReports(),
        kindFilter,
        statusFilter
    ) { reports, kind, status ->
        LostFoundListUiState(
            reports = reports.filter { report ->
                (kind == null || report.kind == kind) &&
                    (status == null || report.status == status)
            },
            kindFilter = kind,
            statusFilter = status
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        LostFoundListUiState()
    )

    fun setKindFilter(kind: String?) {
        kindFilter.value = kind
    }

    fun setStatusFilter(status: String?) {
        statusFilter.value = status
    }
}
