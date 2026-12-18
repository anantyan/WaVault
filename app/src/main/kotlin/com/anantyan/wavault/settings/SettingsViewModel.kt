package com.anantyan.wavault.settings

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.anantyan.wavault.core.datastore.UserPreferencesDataSource
import com.anantyan.wavault.core.model.ThemeMode
import com.anantyan.wavault.core.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val userPreferencesDataSource: UserPreferencesDataSource,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = userPreferencesDataSource.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = UserPreferences(),
        )

    private val _canUseBiometric = MutableStateFlow(checkBiometricAvailable(context))
    val canUseBiometric: StateFlow<Boolean> = _canUseBiometric.asStateFlow()

    fun refreshBiometricAvailability() {
        val available = checkBiometricAvailable(context)
        _canUseBiometric.value = available
        if (!available && preferences.value.biometricLockEnabled) {
            viewModelScope.launch {
                userPreferencesDataSource.setBiometricLockEnabled(false)
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            userPreferencesDataSource.setThemeMode(mode)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            userPreferencesDataSource.setDynamicColor(enabled)
        }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch {
            userPreferencesDataSource.setFontScale(scale)
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        val available = checkBiometricAvailable(context)
        _canUseBiometric.value = available
        viewModelScope.launch {
            userPreferencesDataSource.setBiometricLockEnabled(enabled && available)
        }
    }

    fun setOwnerIdentity(phoneNumber: String, displayName: String) {
        viewModelScope.launch {
            userPreferencesDataSource.setOwnerIdentity(phoneNumber, displayName)
        }
    }

    companion object {
        const val AUTHENTICATORS =
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        fun checkBiometricAvailable(context: Context): Boolean {
            return BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }
    }
}
