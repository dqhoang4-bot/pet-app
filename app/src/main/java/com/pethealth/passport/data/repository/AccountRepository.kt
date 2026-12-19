package com.pethealth.passport.data.repository

import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await

object AccountValidation {
    private val emailRegex = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean = emailRegex.matches(email.trim())

    fun isValidPassword(password: String): Boolean = password.length >= 6

    fun displayNameOrDefault(name: String, fallback: String): String =
        name.trim().ifEmpty { fallback.ifBlank { "Người dùng" } }

    /**
     * Local data may be claimed by at most one remote account. A different account
     * must not silently inherit private local data from another account.
     */
    fun canClaimLocalData(linkedUid: String?, activeUid: String): Boolean =
        linkedUid == null || linkedUid == activeUid
}

data class AccountProfile(
    val uid: String,
    val email: String?,
    val displayName: String,
    val linkedLocalUserId: String
)

class AccountRepository(
    private val authRepository: AuthRepository,
    private val settings: SettingsRepository,
    private val context: android.content.Context? = null
) {
    val isConfigured: Boolean
        get() = authRepository.isConfigured

    fun observeAuthState(): Flow<AuthUser?> = authRepository.observeAuthState()

    val linkedUid: String?
        get() = settings.linkedUid

    fun currentLocalUserId(): String = settings.localUserId

    fun currentProfile(user: AuthUser): AccountProfile = AccountProfile(
        uid = user.uid,
        email = user.email,
        displayName = AccountValidation.displayNameOrDefault(
            user.displayName ?: settings.ownerName,
            settings.ownerName
        ),
        linkedLocalUserId = settings.localUserId
    )

    suspend fun register(email: String, password: String, displayName: String): AuthResult<AuthUser> {
        if (!AccountValidation.isValidEmail(email)) {
            return AuthResult.Error("Email không hợp lệ")
        }
        if (!AccountValidation.isValidPassword(password)) {
            return AuthResult.Error("Mật khẩu cần ít nhất 6 ký tự")
        }
        val cleanName = AccountValidation.displayNameOrDefault(displayName, settings.ownerName)
        val result = authRepository.register(email, password, cleanName)
        if (result is AuthResult.Success) linkAfterAuth(result.value, cleanName)
        return result
    }

    suspend fun login(email: String, password: String): AuthResult<AuthUser> {
        if (!AccountValidation.isValidEmail(email)) {
            return AuthResult.Error("Email không hợp lệ")
        }
        if (!AccountValidation.isValidPassword(password)) {
            return AuthResult.Error("Mật khẩu cần ít nhất 6 ký tự")
        }
        val result = authRepository.login(email, password)
        if (result is AuthResult.Success) linkAfterAuth(result.value, null)
        return result
    }

    fun logout() {
        authRepository.logout()
        settings.localUserId = settings.deviceLocalUserId
    }

    suspend fun resetPassword(email: String): AuthResult<Unit> {
        if (!AccountValidation.isValidEmail(email)) {
            return AuthResult.Error("Email không hợp lệ")
        }
        return authRepository.resetPassword(email)
    }

    suspend fun updateDisplayName(user: AuthUser, newName: String): AuthResult<Unit> {
        val cleanName = AccountValidation.displayNameOrDefault(newName, settings.ownerName)
        settings.ownerName = cleanName
        if (authRepository.isConfigured && context != null) {
            runCatching {
                FirebaseApp.getInstance()
                FirebaseFirestore.getInstance()
                    .collection("users")
                    .document(user.uid)
                    .set(
                        mapOf(
                            "displayName" to cleanName,
                            "updatedAt" to System.currentTimeMillis()
                        ),
                        com.google.firebase.firestore.SetOptions.merge()
                    )
                    .await()
            }.onFailure { error ->
                return AuthResult.Error(error.message ?: "Không cập nhật được hồ sơ trên máy chủ")
            }
        }
        return AuthResult.Success(Unit)
    }

    /** Associates existing local data with the authenticated account (first claim only). */
    fun claimLocalData(uid: String): Boolean {
        if (!AccountValidation.canClaimLocalData(linkedUid, uid)) return false
        if (linkedUid == null) settings.linkedUid = uid
        settings.bindUidToDeviceData(uid)
        return true
    }

    /**
     * Applies the local scope for the signed-in Firebase account. The first account
     * claims the device-local dataset; any other account gets its own local scope so
     * device-owner private data is never shown or uploaded under the wrong UID.
     */
    fun applySessionScope(user: AuthUser, preferredName: String? = null) {
        val uid = user.uid
        val linked = settings.linkedUid
        if (linked == null || linked == uid) {
            if (linked == null) settings.linkedUid = uid
            settings.bindUidToDeviceData(uid)
        } else {
            settings.ensureAccountScope(uid)
        }
        val name = preferredName?.trim()?.takeIf { it.isNotBlank() }
            ?: user.displayName?.trim()?.takeIf { it.isNotBlank() }
            ?: if (linked != null && linked != uid) {
                user.email?.substringBefore("@")?.takeIf { it.isNotBlank() } ?: "Người dùng"
            } else {
                null
            }
        if (name != null) settings.ownerName = name
    }

    private fun linkAfterAuth(user: AuthUser, displayName: String?) {
        applySessionScope(user, displayName)
    }
}
