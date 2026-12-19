package com.pethealth.passport.ui.adoption

import com.pethealth.passport.data.repository.AdoptionRepository
import com.pethealth.passport.di.AppContainer

object AdoptionViewModels {
    fun list(container: AppContainer, myListings: Boolean = false) =
        AdoptionListViewModel(repository(container), myListings)

    fun edit(container: AppContainer, listingId: Long) =
        AdoptionEditViewModel(repository(container), container.petRepository, listingId)

    fun detail(container: AppContainer, listingId: Long) =
        AdoptionDetailViewModel(repository(container), listingId)

    private fun repository(container: AppContainer): AdoptionRepository =
        container.adoptionRepository
}
