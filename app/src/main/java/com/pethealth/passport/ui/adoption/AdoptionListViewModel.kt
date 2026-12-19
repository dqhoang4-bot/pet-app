package com.pethealth.passport.ui.adoption

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.AdoptionApplication
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.repository.AdoptionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class AdoptionListUiState(
    val listings: List<AdoptionListing> = emptyList(),
    val applications: List<AdoptionApplication> = emptyList(),
    val statusFilter: String? = null,
    val speciesFilter: String? = null,
    val showingMyApplications: Boolean = false
)

class AdoptionListViewModel(
    adoptionRepository: AdoptionRepository,
    myListings: Boolean = false
) : ViewModel() {
    private val statusFilter = MutableStateFlow<String?>(null)
    private val speciesFilter = MutableStateFlow<String?>(null)
    private val showingMyApplications = MutableStateFlow(false)

    val state: StateFlow<AdoptionListUiState> = combine(
        if (myListings) adoptionRepository.myListings else adoptionRepository.listings,
        adoptionRepository.observeMyApplications(),
        statusFilter,
        speciesFilter,
        showingMyApplications
    ) { listings, applications, status, species, myApplications ->
        AdoptionListUiState(
            listings = listings.filter { listing ->
                (status == null || listing.status == status) &&
                    (species == null || listing.species == species)
            },
            applications = applications,
            statusFilter = status,
            speciesFilter = species,
            showingMyApplications = myApplications
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AdoptionListUiState()
    )

    fun setStatusFilter(status: String?) {
        statusFilter.value = status
    }

    fun setSpeciesFilter(species: String?) {
        speciesFilter.value = species
    }

    fun showMyApplications(show: Boolean) {
        showingMyApplications.value = show
    }
}
