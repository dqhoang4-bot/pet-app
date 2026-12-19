package com.pethealth.passport.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.pethealth.passport.data.local.entity.Notification
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {
    @Query(
        "SELECT * FROM notifications WHERE recipientUserId = :userId " +
            "ORDER BY createdAt DESC, id DESC"
    )
    fun observeForUser(userId: String): Flow<List<Notification>>

    @Query(
        "SELECT COUNT(*) FROM notifications WHERE recipientUserId = :userId AND read = 0"
    )
    fun observeUnreadCount(userId: String): Flow<Int>

    @Query("SELECT * FROM notifications WHERE id = :id")
    suspend fun get(id: Long): Notification?

    @Query("SELECT * FROM notifications ORDER BY id ASC")
    suspend fun getAllNotifications(): List<Notification>

    @Insert
    suspend fun insert(notification: Notification): Long

    @Query("UPDATE notifications SET read = 1 WHERE id = :id")
    suspend fun markRead(id: Long)

    @Query("UPDATE notifications SET read = 1 WHERE recipientUserId = :userId")
    suspend fun markAllRead(userId: String)

    @Query("DELETE FROM notifications")
    suspend fun deleteAll()
}
