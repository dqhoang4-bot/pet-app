package com.pethealth.passport.ui.adoption

import com.pethealth.passport.data.repository.AdoptionRepository
import com.pethealth.passport.di.AppContainer

object AdoptionViewModels {
    fun list(container: AppContainer) = AdoptionListViewModel(repository(container))

    fun edit(container: AppContainer, listingId: Long) =
        AdoptionEditViewModel(repository(container), container.petRepository, listingId)

    fun detail(container: AppContainer, listingId: Long) =
        AdoptionDetailViewModel(repository(container), listingId)

    // TODO(Integrator): Wire the database DAO and stable local user ID through AppContainer.
    @Suppress("UNUSED_PARAMETER")
    private fun repository(container: AppContainer): AdoptionRepository =
        TODO(
            "TODO(Integrator): expose AdoptionRepository from AppContainer after registering " +
                "adoptionDao and providing localUserId"
        )
}
