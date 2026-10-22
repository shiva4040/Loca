package com.loca.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.data.model.AccidentSensitivity
import com.loca.app.data.model.User
import com.loca.app.data.repository.AuthRepository
import com.loca.app.data.repository.SafetyRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val currentUser: User? = null,
    val sensitivity: AccidentSensitivity = AccidentSensitivity.BALANCED,
    val sosCountdownDuration: Int = 10,
    val locationSharingEnabled: Boolean = true,
    val drivingAnalyticsEnabled: Boolean = true,
    val speedUnit: String = "kmh",
    val speedThresholdKmh: Float = 90.0f,
    val emergencyContactName: String = "",
    val emergencyContactPhone: String = "",
    val isEditProfileDialogOpen: Boolean = false,
    val isLogoutConfirmOpen: Boolean = false,
    val isSavingProfile: Boolean = false,
    val profileErrorMessage: String? = null
)

class SettingsViewModel(
    private val safetyRepository: SafetyRepository = LocaApplication.instance.safetyRepository,
    private val authRepository: AuthRepository = LocaApplication.instance.authRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            authRepository.currentUser.collect { user ->
                if (user != null) {
                    _uiState.update {
                        it.copy(
                            currentUser = user,
                            locationSharingEnabled = user.locationSharingEnabled,
                            drivingAnalyticsEnabled = user.drivingAlertsEnabled,
                            speedUnit = user.speedUnit,
                            speedThresholdKmh = user.speedThresholdKmh,
                            emergencyContactName = user.emergencyContactName ?: "",
                            emergencyContactPhone = user.emergencyContactPhone ?: ""
                        )
                    }
                }
            }
        }
        viewModelScope.launch {
            safetyRepository.sensitivity.collect { sens ->
                _uiState.update { it.copy(sensitivity = sens) }
            }
        }
        viewModelScope.launch {
            safetyRepository.sosCountdownDuration.collect { sec ->
                _uiState.update { it.copy(sosCountdownDuration = sec) }
            }
        }
    }

    fun setSensitivity(sens: AccidentSensitivity) {
        viewModelScope.launch {
            safetyRepository.setSensitivity(sens)
        }
    }

    fun setCountdownDuration(seconds: Int) {
        viewModelScope.launch {
            safetyRepository.setSosCountdownDuration(seconds)
        }
    }

    fun toggleLocationSharing() {
        val newState = !_uiState.value.locationSharingEnabled
        _uiState.update { it.copy(locationSharingEnabled = newState) }
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            authRepository.updateProfileFull(
                name = user.name,
                locationSharingEnabled = newState
            )
        }
    }

    fun toggleDrivingAnalytics() {
        val newState = !_uiState.value.drivingAnalyticsEnabled
        _uiState.update { it.copy(drivingAnalyticsEnabled = newState) }
        val user = _uiState.value.currentUser ?: return
        viewModelScope.launch {
            authRepository.updateProfileFull(
                name = user.name,
                drivingAlertsEnabled = newState
            )
        }
    }

    fun setEditProfileDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isEditProfileDialogOpen = open, profileErrorMessage = null) }
    }

    fun setLogoutConfirmOpen(open: Boolean) {
        _uiState.update { it.copy(isLogoutConfirmOpen = open) }
    }

    fun saveFullProfile(
        name: String,
        phone: String,
        emergencyName: String,
        emergencyPhone: String,
        speedUnit: String,
        speedThresholdKmh: Float,
        locationSharing: Boolean
    ) {
        if (name.isBlank()) {
            _uiState.update { it.copy(profileErrorMessage = "Name cannot be empty") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSavingProfile = true, profileErrorMessage = null) }
            val result = authRepository.updateProfileFull(
                name = name.trim(),
                phone = phone.trim().ifBlank { null },
                emergencyContactName = emergencyName.trim().ifBlank { null },
                emergencyContactPhone = emergencyPhone.trim().ifBlank { null },
                speedUnit = speedUnit,
                speedThresholdKmh = speedThresholdKmh,
                locationSharingEnabled = locationSharing
            )

            result.fold(
                onSuccess = { updated ->
                    _uiState.update {
                        it.copy(
                            currentUser = updated,
                            isSavingProfile = false,
                            isEditProfileDialogOpen = false
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSavingProfile = false,
                            profileErrorMessage = err.message ?: "Failed to save profile changes"
                        )
                    }
                }
            )
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            authRepository.logout()
            _uiState.update { it.copy(isLogoutConfirmOpen = false) }
            onLoggedOut()
        }
    }
}
