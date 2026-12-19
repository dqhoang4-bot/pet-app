package com.pethealth.passport.ui.notification

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.local.entity.Notification
import com.pethealth.passport.data.repository.NotificationRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class NotificationUiState(
    val notifications: List<Notification> = emptyList(),
    val unreadCount: Int = 0
)

class NotificationViewModel(
    private val repository: NotificationRepository
) : ViewModel() {

    val state: StateFlow<NotificationUiState> = combine(
        repository.notifications(),
        repository.unreadCount()
    ) { items, unread ->
        NotificationUiState(notifications = items, unreadCount = unread)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        NotificationUiState()
    )

    suspend fun markRead(id: Long) = repository.markRead(id)

    suspend fun markAllRead() = repository.markAllRead()
}
