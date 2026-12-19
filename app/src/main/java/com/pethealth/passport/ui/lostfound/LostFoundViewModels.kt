package com.pethealth.passport.ui.lostfound

import com.pethealth.passport.data.repository.LostFoundRepository
import com.pethealth.passport.di.AppContainer

object LostFoundViewModels {
    fun list(container: AppContainer, myReports: Boolean = false) =
        LostFoundListViewModel(repository(container), myReports)

    fun edit(container: AppContainer, reportId: Long) =
        LostFoundEditViewModel(repository(container), container.petRepository, reportId)

    fun detail(container: AppContainer, reportId: Long) =
        LostFoundDetailViewModel(repository(container), reportId)

    private fun repository(container: AppContainer): LostFoundRepository =
        container.lostFoundRepository
}
