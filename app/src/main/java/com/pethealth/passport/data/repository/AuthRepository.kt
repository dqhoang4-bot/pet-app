package com.pethealth.passport.data.repository

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?
)

sealed class AuthResult<out T> {
    data class Success<T>(val value: T) : AuthResult<T>()
    data class Error(val message: String) : AuthResult<Nothing>()
}

interface AuthRepository {
    val isConfigured: Boolean
    fun observeAuthState(): Flow<AuthUser?>
    suspend fun register(email: String, password: String, displayName: String): AuthResult<AuthUser>
    suspend fun login(email: String, password: String): AuthResult<AuthUser>
    fun logout()
    suspend fun resetPassword(email: String): AuthResult<Unit>
}

/**
 * Firebase Auth implementation. Safe to use when google-services.json is absent:
 * all operations fail gracefully with AuthResult.Error and observeAuthState emits null,
 * so the local-first app keeps working offline.
 */
class FirebaseAuthRepository(
    private val context: Context?
) : AuthRepository {

    private val configured: Boolean by lazy {
        val ctx = context ?: return@lazy false
        runCatching { FirebaseApp.getApps(ctx).isNotEmpty() }.getOrDefault(false)
    }

    override val isConfigured: Boolean
        get() = configured

    private fun auth(): FirebaseAuth? = if (configured) {
        runCatching { FirebaseAuth.getInstance() }.getOrNull()
    } else {
        null
    }

    override fun observeAuthState(): Flow<AuthUser?> = callbackFlow {
        val firebaseAuth = auth()
        if (firebaseAuth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser?.toAuthUser())
        }
        firebaseAuth.addAuthStateListener(listener)
        trySend(firebaseAuth.currentUser?.toAuthUser())
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    override suspend fun register(
        email: String,
        password: String,
        displayName: String
    ): AuthResult<AuthUser> {
        val firebaseAuth = auth() ?: return notConfigured()
        return runCatching {
            val result = firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Không tạo được tài khoản")
            val cleanName = displayName.trim()
            if (cleanName.isNotEmpty()) {
                val request = UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()
                user.updateProfile(request).await()
            }
            AuthResult.Success(user.toAuthUser().copy(displayName = cleanName.ifEmpty { user.displayName }))
        }.getOrElse { AuthResult.Error(it.message ?: "Đăng ký thất bại") }
    }

    override suspend fun login(email: String, password: String): AuthResult<AuthUser> {
        val firebaseAuth = auth() ?: return notConfigured()
        return runCatching {
            val result = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
            val user = result.user ?: error("Không đăng nhập được")
            AuthResult.Success(user.toAuthUser())
        }.getOrElse { AuthResult.Error(it.message ?: "Đăng nhập thất bại") }
    }

    override fun logout() {
        auth()?.signOut()
    }

    override suspend fun resetPassword(email: String): AuthResult<Unit> {
        val firebaseAuth = auth() ?: return notConfigured()
        return runCatching {
            firebaseAuth.sendPasswordResetEmail(email.trim()).await()
            AuthResult.Success(Unit)
        }.getOrElse { AuthResult.Error(it.message ?: "Không gửi được email đặt lại mật khẩu") }
    }

    private fun notConfigured(): AuthResult.Error = AuthResult.Error(
        "Firebase chưa được cấu hình (thiếu app/google-services.json)"
    )

    private fun com.google.firebase.auth.FirebaseUser.toAuthUser(): AuthUser =
        AuthUser(uid = uid, email = email, displayName = displayName)
}
