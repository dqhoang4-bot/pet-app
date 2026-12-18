package com.pethealth.passport.ui.lostfound

import com.pethealth.passport.data.repository.LostFoundRepository
import com.pethealth.passport.di.AppContainer

object LostFoundViewModels {
    fun list(container: AppContainer) = LostFoundListViewModel(repository(container))

    fun edit(container: AppContainer, reportId: Long) =
        LostFoundEditViewModel(repository(container), container.petRepository, reportId)

    fun detail(container: AppContainer, reportId: Long) =
        LostFoundDetailViewModel(repository(container), reportId)

    // TODO(Integrator): Wire the database DAO and stable local user ID through AppContainer.
    @Suppress("UNUSED_PARAMETER")
    private fun repository(container: AppContainer): LostFoundRepository =
        TODO(
            "TODO(Integrator): expose LostFoundRepository from AppContainer after registering " +
                "lostFoundDao and providing localUserId"
        )
}
