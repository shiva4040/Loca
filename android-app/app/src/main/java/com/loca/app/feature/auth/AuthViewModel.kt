package com.loca.app.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.data.repository.AuthRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AuthUiState(
    val email: String = "",
    val password: String = "",
    val name: String = "",
    val confirmPassword: String = "",
    val isPasswordVisible: Boolean = false,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null
)

class AuthViewModel(
    private val authRepository: AuthRepository = LocaApplication.instance.authRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun onEmailChange(email: String) {
        _uiState.update { it.copy(email = email, errorMessage = null) }
    }

    fun onPasswordChange(password: String) {
        _uiState.update { it.copy(password = password, errorMessage = null) }
    }

    fun onNameChange(name: String) {
        _uiState.update { it.copy(name = name, errorMessage = null) }
    }

    fun onConfirmPasswordChange(confirm: String) {
        _uiState.update { it.copy(confirmPassword = confirm, errorMessage = null) }
    }

    fun togglePasswordVisibility() {
        _uiState.update { it.copy(isPasswordVisible = !it.isPasswordVisible) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun setError(message: String) {
        _uiState.update { it.copy(isLoading = false, errorMessage = message) }
    }

    fun loginWithGoogle(idToken: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authRepository.loginWithGoogle(idToken)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false) }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Google sign-in failed."
                    )
                }
            }
        }
    }

    fun login(onSuccess: () -> Unit) {
        val email = _uiState.value.email.trim()
        val password = _uiState.value.password

        if (email.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Email cannot be empty") }
            return
        }
        if (password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Password cannot be empty") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authRepository.login(email, password)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false) }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message?.takeIf { msg -> msg.isNotBlank() } ?: "Login failed. Please check credentials."
                    )
                }
            }
        }
    }

    fun signup(onSuccess: () -> Unit) {
        val name = _uiState.value.name.trim()
        val email = _uiState.value.email.trim()
        val password = _uiState.value.password
        val confirm = _uiState.value.confirmPassword

        if (name.length < 2) {
            _uiState.update { it.copy(errorMessage = "Name must be between 2 and 100 characters") }
            return
        }
        if (email.isBlank() || !email.contains("@")) {
            _uiState.update { it.copy(errorMessage = "Please enter a valid email address") }
            return
        }
        if (password.length < 8) {
            _uiState.update { it.copy(errorMessage = "Password must be at least 8 characters long") }
            return
        }
        if (password != confirm) {
            _uiState.update { it.copy(errorMessage = "Passwords do not match") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val result = authRepository.signup(name, email, password)
            if (result.isSuccess) {
                _uiState.update { it.copy(isLoading = false) }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message?.takeIf { msg -> msg.isNotBlank() } ?: "Registration failed. Please try again."
                    )
                }
            }
        }
    }

    fun requestPasswordReset(email: String, onCodeReady: (String) -> Unit, onError: (String) -> Unit) {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            onError("Please enter a valid email address")
            return
        }
        viewModelScope.launch {
            val result = authRepository.requestPasswordReset(cleanEmail)
            if (result.isSuccess) {
                onCodeReady(result.getOrDefault(""))
            } else {
                onError(result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "Could not generate reset code")
            }
        }
    }

    fun resetPassword(email: String, otp: String, newPassword: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (otp.trim().length < 4) {
            onError("Enter the 6-digit verification code")
            return
        }
        if (newPassword.length < 8) {
            onError("New password must be at least 8 characters")
            return
        }
        viewModelScope.launch {
            val result = authRepository.resetPassword(email.trim(), otp.trim(), newPassword)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        email = email.trim(),
                        password = "",
                        errorMessage = null,
                        successMessage = "Password reset successfully! Please log in with your new password."
                    )
                }
                onSuccess()
            } else {
                onError(result.exceptionOrNull()?.message?.takeIf { it.isNotBlank() } ?: "Password reset failed")
            }
        }
    }
}
