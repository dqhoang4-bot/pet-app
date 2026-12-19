package com.pethealth.passport.data.repository

import com.pethealth.passport.data.local.dao.NotificationDao
import com.pethealth.passport.data.local.entity.Notification
import kotlinx.coroutines.flow.Flow

class NotificationRepository(
    private val dao: NotificationDao,
    private val userIdProvider: () -> String
) {
    fun notifications(): Flow<List<Notification>> = dao.observeForUser(userIdProvider())

    fun unreadCount(): Flow<Int> = dao.observeUnreadCount(userIdProvider())

    suspend fun markRead(id: Long) = dao.markRead(id)

    suspend fun markAllRead() = dao.markAllRead(userIdProvider())
}
