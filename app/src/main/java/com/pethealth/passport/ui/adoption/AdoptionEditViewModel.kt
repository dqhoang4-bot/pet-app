package com.pethealth.passport.ui.adoption

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.AdoptionListing
import com.pethealth.passport.data.local.entity.Pet
import com.pethealth.passport.data.repository.AdoptionRepository
import com.pethealth.passport.data.repository.PetRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AdoptionEditViewModel(
    private val adoptionRepository: AdoptionRepository,
    petRepository: PetRepository,
    private val listingId: Long
) : ViewModel() {
    val pets: StateFlow<List<Pet>> = petRepository.pets.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        emptyList()
    )

    private val _listing = MutableStateFlow<AdoptionListing?>(null)
    val listing: StateFlow<AdoptionListing?> = _listing.asStateFlow()

    private val _loaded = MutableStateFlow(listingId == 0L)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _loadError = MutableStateFlow<String?>(null)
    val loadError: StateFlow<String?> = _loadError.asStateFlow()

    init {
        if (listingId > 0L) {
            viewModelScope.launch {
                try {
                    val loadedListing = adoptionRepository.getListing(listingId)
                    if (!adoptionRepository.isOwnerOfListing(listingId)) {
                        throw SecurityException("Only the listing owner can edit this listing")
                    }
                    if (loadedListing.status == AdoptionListing.STATUS_ADOPTED ||
                        loadedListing.status == AdoptionListing.STATUS_CLOSED
                    ) {
                        throw IllegalStateException(
                            "Adoption listing ${listingId} cannot be edited from status ${loadedListing.status}"
                        )
                    }
                    _listing.value = loadedListing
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

    suspend fun save(listing: AdoptionListing, now: Long = System.currentTimeMillis()): Long {
        return if (listingId == 0L) {
            adoptionRepository.createListing(listing, now)
        } else {
            adoptionRepository.updateListing(listing, now)
            listingId
        }
    }
}
