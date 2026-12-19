package com.pethealth.passport.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pethealth.passport.data.repository.AccountProfile
import com.pethealth.passport.data.repository.AccountRepository
import com.pethealth.passport.data.repository.AuthResult
import com.pethealth.passport.data.repository.AuthUser
import com.pethealth.passport.data.remote.SyncRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AccountUiState(
    val isConfigured: Boolean = false,
    val user: AuthUser? = null,
    val profile: AccountProfile? = null,
    val linkedUid: String? = null,
    val loading: Boolean = false,
    val syncing: Boolean = false,
    val message: String? = null,
    val error: String? = null
)

class AccountViewModel(
    private val repository: AccountRepository,
    private val syncRepository: SyncRepository? = null
) : ViewModel() {

    private val _state = MutableStateFlow(
        AccountUiState(
            isConfigured = repository.isConfigured,
            linkedUid = repository.linkedUid
        )
    )
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            repository.observeAuthState().collect { user ->
                _state.update { current ->
                    current.copy(
                        user = user,
                        profile = user?.let { repository.currentProfile(it) },
                        linkedUid = repository.linkedUid
                    )
                }
            }
        }
    }

    fun login(email: String, password: String) {
        runAction("Đã đăng nhập") { repository.login(email, password) }
    }

    fun register(email: String, password: String, displayName: String) {
        runAction("Đã tạo tài khoản và liên kết dữ liệu local") {
            repository.register(email, password, displayName)
        }
    }

    fun resetPassword(email: String) {
        runAction("Đã gửi email đặt lại mật khẩu") { repository.resetPassword(email) }
    }

    fun logout() {
        repository.logout()
        _state.update {
            it.copy(
                message = "Đã đăng xuất",
                error = null,
                linkedUid = repository.linkedUid
            )
        }
    }

    fun updateDisplayName(name: String) {
        val user = _state.value.user ?: return
        runAction("Đã cập nhật tên hiển thị") { repository.updateDisplayName(user, name) }
    }

    fun syncNow() {
        val repo = syncRepository ?: return
        if (_state.value.syncing || _state.value.user == null) return
        _state.update { it.copy(syncing = true, message = null, error = null) }
        viewModelScope.launch {
            val result = runCatching { repo.syncAll() }
            _state.update { current ->
                result.fold(
                    onSuccess = { summary ->
                        current.copy(
                            syncing = false,
                            message = summary.message ?: "Đã đồng bộ xong",
                            error = if (!summary.available) summary.message else null
                        )
                    },
                    onFailure = { error ->
                        current.copy(
                            syncing = false,
                            error = error.message ?: "Đồng bộ thất bại"
                        )
                    }
                )
            }
        }
    }

    fun consumeTransientMessage() {
        _state.update { it.copy(message = null, error = null) }
    }

    private fun runAction(successMessage: String, block: suspend () -> AuthResult<*>) {
        _state.update { it.copy(loading = true, message = null, error = null) }
        viewModelScope.launch {
            val result = runCatching { block() }.getOrElse { AuthResult.Error(it.message ?: "Lỗi không xác định") }
            _state.update { current ->
                when (result) {
                    is AuthResult.Success -> current.copy(
                        loading = false,
                        message = successMessage,
                        error = null,
                        linkedUid = repository.linkedUid
                    )
                    is AuthResult.Error -> current.copy(
                        loading = false,
                        error = result.message
                    )
                }
            }
        }
    }
}
