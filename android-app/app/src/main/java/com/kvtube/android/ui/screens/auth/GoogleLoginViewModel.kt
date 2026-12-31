package com.kvtube.android.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kvtube.android.data.auth.DeviceLoginChallenge
import com.kvtube.android.data.auth.DevicePollResult
import com.kvtube.android.data.auth.YouTubeAccountProfile
import com.kvtube.android.data.auth.YouTubeAuthManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GoogleLoginUiState(
    val isLoadingCode: Boolean = false,
    val userCode: String = "",
    val verificationUrl: String = "https://www.google.com/device",
    val statusMessage: String = "",
    val errorMessage: String? = null,
    val signedInProfile: YouTubeAccountProfile? = null,
    val isSignedIn: Boolean = false
)

@HiltViewModel
class GoogleLoginViewModel @Inject constructor(
    private val authManager: YouTubeAuthManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(GoogleLoginUiState())
    val uiState: StateFlow<GoogleLoginUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null
    private var currentChallenge: DeviceLoginChallenge? = null

    init {
        viewModelScope.launch {
            authManager.ensureLoaded()
            val s = authManager.authState.value
            if (s.signedIn) {
                _uiState.value = GoogleLoginUiState(
                    isSignedIn = true,
                    signedInProfile = s.profile,
                    statusMessage = "Signed in as ${s.profile?.name ?: "YouTube Account"}"
                )
            } else {
                startLogin()
            }
        }
    }

    fun startLogin() {
        pollJob?.cancel()
        _uiState.value = GoogleLoginUiState(isLoadingCode = true, statusMessage = "Requesting Google device code…")
        pollJob = viewModelScope.launch {
            try {
                val challenge = authManager.startDeviceLogin()
                currentChallenge = challenge
                _uiState.value = GoogleLoginUiState(
                    isLoadingCode = false,
                    userCode = challenge.userCode,
                    verificationUrl = challenge.verificationUrl,
                    statusMessage = "Waiting for approval in browser…"
                )
                pollLoop(challenge)
            } catch (e: Exception) {
                _uiState.value = GoogleLoginUiState(
                    isLoadingCode = false,
                    errorMessage = e.message ?: "Failed to start Google sign-in"
                )
            }
        }
    }

    private suspend fun pollLoop(challenge: DeviceLoginChallenge) {
        var intervalMs = challenge.intervalSec * 1000L
        val deadline = System.currentTimeMillis() + challenge.expiresIn * 1000L
        while (System.currentTimeMillis() < deadline) {
            delay(intervalMs)
            when (val res = runCatching { authManager.pollDeviceLogin(challenge) }.getOrNull()) {
                is DevicePollResult.Pending -> Unit
                is DevicePollResult.SlowDown -> intervalMs = (intervalMs + 2000L).coerceAtMost(15_000L)
                is DevicePollResult.Expired -> {
                    _uiState.value = _uiState.value.copy(
                        errorMessage = res.message,
                        statusMessage = ""
                    )
                    return
                }
                is DevicePollResult.SignedIn -> {
                    _uiState.value = GoogleLoginUiState(
                        isSignedIn = true,
                        signedInProfile = res.profile,
                        statusMessage = "Signed in as ${res.profile.name}"
                    )
                    return
                }
                null -> Unit
            }
        }
        _uiState.value = _uiState.value.copy(
            errorMessage = "Device code expired. Tap Generate New Code to try again.",
            statusMessage = ""
        )
    }

    fun skipLogin(onDone: () -> Unit) {
        pollJob?.cancel()
        viewModelScope.launch {
            authManager.skipLogin()
            onDone()
        }
    }

    override fun onCleared() {
        pollJob?.cancel()
        super.onCleared()
    }
}
