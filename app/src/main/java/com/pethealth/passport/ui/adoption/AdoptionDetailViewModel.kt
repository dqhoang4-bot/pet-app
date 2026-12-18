package com.pethealth.passport.ui.adoption

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.repository.AdoptionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AdoptionDetailUiState(
    val listing: AdoptionListing? = null,
    val applications: List<AdoptionApplication> = emptyList(),
    val isOwner: Boolean = false,
    val loaded: Boolean = false
)

class AdoptionDetailViewModel(
    private val adoptionRepository: AdoptionRepository,
    private val listingId: Long
) : ViewModel() {
    private val _isOwner = MutableStateFlow(false)
    private val _loaded = MutableStateFlow(false)
    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    val state: StateFlow<AdoptionDetailUiState> = combine(
        adoptionRepository.observeListing(listingId),
        adoptionRepository.observeApplications(listingId),
        _isOwner,
        _loaded
    ) { listing, applications, isOwner, loaded ->
        AdoptionDetailUiState(
            listing = listing,
            applications = applications,
            isOwner = isOwner,
            loaded = loaded
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AdoptionDetailUiState()
    )

    init {
        viewModelScope.launch {
            try {
                adoptionRepository.getListing(listingId)
                _isOwner.value = adoptionRepository.isOwnerOfListing(listingId)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _loadError.value = error.message
            } finally {
                _loaded.value = true
            }
        }
    }

    suspend fun apply(
        phone: String,
        email: String,
        message: String
    ): Long = adoptionRepository.applyForAdoption(
        listingId = listingId,
        contactPhone = phone,
        contactEmail = email,
        message = message
    )

    suspend fun accept(applicationId: Long) =
        adoptionRepository.acceptApplication(listingId, applicationId)

    suspend fun reject(applicationId: Long) =
        adoptionRepository.rejectApplication(listingId, applicationId)

    suspend fun close() = adoptionRepository.closeListing(listingId)

    suspend fun delete() = adoptionRepository.deleteListing(listingId)
}
