package com.pethealth.passport.data.repository

import android.content.Context
import androidx.core.content.edit
import java.util.UUID

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("pet_health_settings", Context.MODE_PRIVATE)

    val deviceLocalUserId: String
        get() {
            val existing = prefs.getString("local_user_id", null)
            if (!existing.isNullOrBlank()) return existing
            val created = UUID.randomUUID().toString()
            prefs.edit(commit = true) { putString("local_user_id", created) }
            return created
        }

    /**
     * Active local data scope. Defaults to the device owner's local dataset; when a
     * different Firebase account signs in on the same device, this switches to that
     * account's own scope so private local data from the device owner stays hidden.
     */
    var localUserId: String
        get() = prefs.getString("active_local_user_id", null)
            ?.takeIf { it.isNotBlank() } ?: deviceLocalUserId
        set(value) = prefs.edit(commit = true) {
            if (value == deviceLocalUserId) remove("active_local_user_id")
            else putString("active_local_user_id", value)
        }

    var language: String
        get() = prefs.getString("language", "vi") ?: "vi"
        set(value) = prefs.edit { putString("language", value) }

    var ownerName: String
        get() = prefs.getString("owner_name", "Người nuôi thú cưng") ?: "Người nuôi thú cưng"
        set(value) = prefs.edit { putString("owner_name", value) }

    var reminderEnabled: Boolean
        get() = prefs.getBoolean("reminder_enabled", true)
        set(value) = prefs.edit { putBoolean("reminder_enabled", value) }

    var reminderHour: Int
        get() = prefs.getInt("reminder_hour", 9)
        set(value) = prefs.edit { putInt("reminder_hour", value) }

    var seeded: Boolean
        get() = prefs.getBoolean("seeded", false)
        set(value) = prefs.edit { putBoolean("seeded", value) }

    var linkedUid: String?
        get() = prefs.getString("linked_uid", null)
        set(value) = prefs.edit {
            if (value == null) remove("linked_uid") else putString("linked_uid", value)
        }

    fun isEnglish(): Boolean = language == "en"

    fun localUserIdForUid(uid: String): String? =
        prefs.getString("scope_for_$uid", null)?.takeIf { it.isNotBlank() }

    fun uidForLocalUserId(localId: String): String? =
        prefs.getString("scope_uid_$localId", null)?.takeIf { it.isNotBlank() }

    /** Binds the first Firebase account to the existing device-local dataset. */
    fun bindUidToDeviceData(uid: String): String {
        val scope = deviceLocalUserId
        prefs.edit(commit = true) {
            putString("scope_for_$uid", scope)
            putString("scope_uid_$scope", uid)
        }
        localUserId = scope
        return scope
    }

    /** Returns (creating if needed) a dedicated local scope for a non-owner account. */
    fun ensureAccountScope(uid: String): String {
        val existing = localUserIdForUid(uid)
        if (existing != null) {
            localUserId = existing
            return existing
        }
        val created = UUID.randomUUID().toString()
        prefs.edit(commit = true) {
            putString("scope_for_$uid", created)
            putString("scope_uid_$created", uid)
        }
        localUserId = created
        return created
    }
}
