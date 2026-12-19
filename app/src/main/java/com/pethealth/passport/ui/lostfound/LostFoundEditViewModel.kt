package com.pethealth.passport.ui.lostfound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.repository.LostFoundRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LostFoundEditViewModel(
    private val lostFoundRepository: LostFoundRepository,
    petRepository: PetRepository,
    private val reportId: Long
) : ViewModel() {
    val pets: StateFlow<List<Pet>> = petRepository.pets.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    private val _report = MutableStateFlow<LostFoundReport?>(null)
    val report: StateFlow<LostFoundReport?> = _report.asStateFlow()

    private val _loaded = MutableStateFlow(reportId == 0L)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    init {
        if (reportId > 0L) {
            viewModelScope.launch {
                try {
                    val loadedReport = lostFoundRepository.getReport(reportId)
                    if (!lostFoundRepository.isOwnerOfReport(reportId)) {
                        throw SecurityException("Only the report owner can edit this report")
                    }
                    if (loadedReport.status != LostFoundReport.STATUS_ACTIVE) {
                        throw IllegalStateException(
                            "Lost/found report $reportId cannot be edited from status ${loadedReport.status}"
                        )
                    }
                    _report.value = loadedReport
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    _loadError.value = error.message
                } finally {
                    _loaded.value = true
                }
            }
        }
    }

    suspend fun save(report: LostFoundReport, now: Long = System.currentTimeMillis()): Long {
        return if (reportId == 0L) {
            lostFoundRepository.createReport(report, now)
        } else {
            lostFoundRepository.updateReport(report, now)
            reportId
        }
    }
}
