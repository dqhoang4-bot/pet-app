package com.pethealth.passport.ui.lostfound

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.LostFoundReport
import com.pethealth.passport.data.local.entity.LostFoundSighting
import com.pethealth.passport.data.repository.LostFoundRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LostFoundDetailUiState(
    val report: LostFoundReport? = null,
    val sightings: List<LostFoundSighting> = emptyList(),
    val isOwner: Boolean = false,
    val loaded: Boolean = false
)

class LostFoundDetailViewModel(
    private val lostFoundRepository: LostFoundRepository,
    private val reportId: Long
) : ViewModel() {
    private val _isOwner = MutableStateFlow(false)
    private val _loaded = MutableStateFlow(false)
    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    val state: StateFlow<LostFoundDetailUiState> = combine(
        lostFoundRepository.observeReport(reportId),
        lostFoundRepository.observeSightings(reportId),
        _isOwner,
        _loaded
    ) { report, sightings, isOwner, loaded ->
        LostFoundDetailUiState(
            report = report,
            sightings = sightings,
            isOwner = isOwner,
            loaded = loaded
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        LostFoundDetailUiState()
    )

    init {
        viewModelScope.launch {
            try {
                lostFoundRepository.getReport(reportId)
                _isOwner.value = lostFoundRepository.isOwnerOfReport(reportId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _loadError.value = error.message
            } finally {
                _loaded.value = true
            }
        }
    }

    suspend fun addSighting(sighting: LostFoundSighting): Long =
        lostFoundRepository.addSighting(sighting)

    suspend fun markReunited() = lostFoundRepository.markReunited(reportId)

    suspend fun closeReport() = lostFoundRepository.closeReport(reportId)
}
