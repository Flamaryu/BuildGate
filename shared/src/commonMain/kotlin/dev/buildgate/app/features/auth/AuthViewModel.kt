package dev.buildgate.app.features.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.buildgate.app.entities.auth.model.AuthSession
import dev.buildgate.app.entities.auth.repository.AuthRepository
import dev.buildgate.app.entities.auth.repository.DisplayNameAvailability
import dev.buildgate.app.entities.testerprofile.model.KarmaEntry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AuthUiEvent {
    data class ShowMessage(val message: String) : AuthUiEvent
}

class AuthViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {

    val sessionState: StateFlow<AuthSession> = authRepository.getAuthSession()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AuthSession())

    @OptIn(ExperimentalCoroutinesApi::class)
    val karmaLedger: StateFlow<List<KarmaEntry>> = sessionState
        .flatMapLatest { session ->
            val uid = session.user?.id
            if (uid != null) authRepository.getKarmaLedger(uid) else flowOf(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _eventChannel = Channel<AuthUiEvent>(Channel.BUFFERED)
    val eventFlow = _eventChannel.receiveAsFlow()

    private val _emailInput = MutableStateFlow("")
    val emailInput = _emailInput.asStateFlow()

    private val _usernameInput = MutableStateFlow("")
    val usernameInput = _usernameInput.asStateFlow()

    private val _passwordInput = MutableStateFlow("")
    val passwordInput = _passwordInput.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy = _isBusy.asStateFlow()

    private val _displayNameStatus = MutableStateFlow<DisplayNameAvailability?>(null)
    val displayNameStatus: StateFlow<DisplayNameAvailability?> = _displayNameStatus.asStateFlow()

    private val _isCheckingDisplayName = MutableStateFlow(false)
    val isCheckingDisplayName: StateFlow<Boolean> = _isCheckingDisplayName.asStateFlow()

    private var availabilityCheckJob: Job? = null

    fun onEmailChanged(email: String) { _emailInput.value = email }
    fun onPasswordChanged(pass: String) { _passwordInput.value = pass }

    fun onUsernameChanged(username: String) {
        _usernameInput.value = username
        availabilityCheckJob?.cancel()
        val trimmed = username.trim()
        if (trimmed.isBlank()) {
            _displayNameStatus.value = null
            _isCheckingDisplayName.value = false
            return
        }
        if (trimmed.length < 2) {
            _displayNameStatus.value = DisplayNameAvailability(
                query = trimmed,
                isAvailable = false,
                errorMessage = "Display name must be at least 2 characters."
            )
            _isCheckingDisplayName.value = false
            return
        }
        _isCheckingDisplayName.value = true
        availabilityCheckJob = viewModelScope.launch {
            delay(350L)
            val result = authRepository.checkDisplayNameAvailability(trimmed)
            if (_usernameInput.value.trim() == trimmed) {
                _displayNameStatus.value = result
                _isCheckingDisplayName.value = false
            }
        }
    }

    fun selectSuggestedDisplayName(suggestion: String) {
        availabilityCheckJob?.cancel()
        _usernameInput.value = suggestion
        _isCheckingDisplayName.value = false
        _displayNameStatus.value = DisplayNameAvailability(
            query = suggestion,
            isAvailable = true
        )
    }

    private fun friendlyAuthError(err: Throwable, fallback: String): String {
        val raw = err.message.orEmpty()
        return when {
            raw.contains("missing email or phone", ignoreCase = true) ->
                "Please enter your email address and password."
            raw.contains("invalid login credentials", ignoreCase = true) ||
                raw.contains("invalid_credentials", ignoreCase = true) ->
                "Incorrect email or password. Try again or tap Forgot Password."
            raw.contains("email not confirmed", ignoreCase = true) ->
                "Please confirm your email address using the link in your inbox before signing in."
            raw.contains("already registered", ignoreCase = true) ||
                raw.contains("user_already_exists", ignoreCase = true) ||
                raw.contains("profiles_email_lower_unique_idx", ignoreCase = true) ->
                "That email is already registered — switch to Sign In instead."
            raw.contains("profiles_username_lower_unique_idx", ignoreCase = true) ->
                "That handle was just taken — pick one of the suggestions."
            raw.contains("weak_password", ignoreCase = true) ||
                raw.contains("password should be at least", ignoreCase = true) ->
                "Please choose a stronger password (at least 6 characters)."
            raw.contains("same_password", ignoreCase = true) ||
                raw.contains("different from the old password", ignoreCase = true) ->
                "Your new password must be different from your current password."
            raw.contains("rate limit", ignoreCase = true) ||
                raw.contains("over_email_send_rate_limit", ignoreCase = true) ||
                raw.contains("too many requests", ignoreCase = true) ->
                "Too many attempts right now — please wait a minute and try again."
            raw.contains("manual linking", ignoreCase = true) ->
                "Google account linking isn't enabled yet. Try signing in with Google directly."
            raw.contains("unable to resolve host", ignoreCase = true) ||
                raw.contains("timeout", ignoreCase = true) ||
                raw.contains("failed to connect", ignoreCase = true) ->
                "Couldn't connect right now. Check your internet connection and try again."
            else -> {
                // Strip any supabase-kt URL / Headers / Http Method diagnostic dump
                val cleaned = raw
                    .substringBefore("URL:")
                    .substringBefore("Headers:")
                    .substringBefore("Http Method:")
                    .lineSequence()
                    .map { it.trim() }
                    .filter { it.isNotBlank() && !it.equals("validation_failed", ignoreCase = true) }
                    .firstOrNull()
                    ?.removeSuffix(": validation_failed")
                    ?.trim()
                    .orEmpty()
                if (cleaned.length in 4..140) cleaned else fallback
            }
        }
    }

    fun signInWithGoogle() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.signInWithGoogle()
            _isBusy.value = false
            res.fold(
                onSuccess = { session ->
                    val msg = if (session.isLoggedIn) {
                        "Signed in with Google account"
                    } else {
                        "Continuing Google Sign-In in browser..."
                    }
                    _eventChannel.send(AuthUiEvent.ShowMessage(msg))
                },
                onFailure = { _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(it, "Couldn't sign in with Google right now."))) }
            )
        }
    }

    fun signInWithEmail() {
        val cleanEmail = _emailInput.value.trim()
        val pass = _passwordInput.value
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Please enter a valid email address."))
            }
            return
        }
        if (pass.isBlank()) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Please enter your password."))
            }
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.signInWithEmail(cleanEmail, pass)
            _isBusy.value = false
            res.fold(
                onSuccess = { session ->
                    val displayName = session.profile?.username?.takeIf { it.isNotBlank() }
                        ?: session.user?.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
                        ?: cleanEmail.substringBefore("@").ifBlank { "BuildGate Tester" }
                    _eventChannel.send(AuthUiEvent.ShowMessage("Signed in as $displayName"))
                },
                onFailure = { _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(it, "Couldn't sign in. Check your email and password."))) }
            )
        }
    }

    fun signUpWithEmail() {
        val cleanName = _usernameInput.value.trim()
        val cleanEmail = _emailInput.value.trim()
        if (cleanName.length < 2) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Choose a display name (at least 2 characters)."))
            }
            return
        }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Please enter a valid email address."))
            }
            return
        }
        if (_passwordInput.value.length < 6) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Password must be at least 6 characters."))
            }
            return
        }

        viewModelScope.launch {
            _isBusy.value = true
            val availability = authRepository.checkDisplayNameAvailability(cleanName)
            _displayNameStatus.value = availability
            if (!availability.isAvailable) {
                _isBusy.value = false
                _eventChannel.send(
                    AuthUiEvent.ShowMessage(
                        availability.errorMessage ?: "'$cleanName' is already taken — pick one of the 3 free suggestions below!"
                    )
                )
                return@launch
            }

            val res = authRepository.signUpWithEmail(cleanEmail, _passwordInput.value, cleanName)
            _isBusy.value = false
            res.fold(
                onSuccess = { _eventChannel.send(AuthUiEvent.ShowMessage("Account created! +50 Starter Karma added")) },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(err, "Couldn't create your account right now.")))
                }
            )
        }
    }

    fun signOut() {
        viewModelScope.launch {
            authRepository.signOut()
            _eventChannel.send(AuthUiEvent.ShowMessage("Signed out"))
        }
    }

    fun sendPasswordResetEmail(email: String, isAndroid: Boolean) {
        val clean = email.trim()
        if (clean.isBlank() || !clean.contains("@")) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Enter the email address on your account."))
            }
            return
        }
        val redirectUrl = if (isAndroid) {
            "buildgate://auth?type=recovery"
        } else {
            "https://buildgatehub.com/hub?type=recovery"
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.sendPasswordResetEmail(clean, redirectUrl)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _eventChannel.send(AuthUiEvent.ShowMessage("📩 Password reset link sent to $clean — check your inbox!"))
                },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(err, "Couldn't send password reset email right now.")))
                }
            )
        }
    }

    suspend fun checkHandleAvailability(handle: String): DisplayNameAvailability =
        authRepository.checkDisplayNameAvailability(handle)

    fun updateDisplayName(newHandle: String, onSuccess: () -> Unit = {}) {
        val clean = newHandle.trim()
        if (clean.length < 2) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Handle must be at least 2 characters."))
            }
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.updateDisplayName(clean)
            _isBusy.value = false
            res.fold(
                onSuccess = { saved ->
                    onSuccess()
                    _eventChannel.send(AuthUiEvent.ShowMessage("✅ Handle updated to @$saved"))
                },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(err, "Couldn't update handle right now.")))
                }
            )
        }
    }

    fun updateEmail(newEmail: String, onSuccess: () -> Unit = {}) {
        val clean = newEmail.trim()
        if (clean.isBlank() || !clean.contains("@")) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Enter a valid new email address."))
            }
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.updateEmail(clean)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    onSuccess()
                    _eventChannel.send(
                        AuthUiEvent.ShowMessage("📩 Confirmation sent to $clean — click the link in your inbox to finish switching emails.")
                    )
                },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(err, "Couldn't update email address right now.")))
                }
            )
        }
    }

    fun updatePassword(newPassword: String, onSuccess: () -> Unit = {}) {
        if (newPassword.length < 6) {
            viewModelScope.launch {
                _eventChannel.send(AuthUiEvent.ShowMessage("Password must be at least 6 characters."))
            }
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.updatePassword(newPassword)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    onSuccess()
                    _eventChannel.send(AuthUiEvent.ShowMessage("✅ Password updated!"))
                },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(err, "Couldn't update password right now.")))
                }
            )
        }
    }

    fun linkGoogleAccount() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.linkGoogleIdentity()
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _eventChannel.send(AuthUiEvent.ShowMessage("Opening Google to link your account..."))
                },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(err, "Couldn't start Google account linking right now.")))
                }
            )
        }
    }

    fun dismissPasswordRecoveryPrompt() {
        authRepository.clearPasswordRecoveryPending()
    }

    fun updateCommunityLaunchAlerts(enabled: Boolean) {
        viewModelScope.launch {
            val res = authRepository.updateCommunityLaunchAlerts(enabled)
            res.fold(
                onSuccess = {
                    _eventChannel.send(
                        AuthUiEvent.ShowMessage(
                            if (enabled) "🚀 Daily Live on Play Digest enabled (6 PM local)"
                            else "🔕 Daily Live on Play Digest muted"
                        )
                    )
                },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(err.message ?: "Couldn't update notification preference."))
                }
            )
        }
    }

    fun updateNewAppsDigestAlerts(enabled: Boolean) {
        viewModelScope.launch {
            val res = authRepository.updateNewAppsDigestAlerts(enabled)
            res.fold(
                onSuccess = {
                    _eventChannel.send(
                        AuthUiEvent.ShowMessage(
                            if (enabled) "🧪 Daily New Apps Digest enabled (11 AM local)"
                            else "🔕 Daily New Apps Digest muted"
                        )
                    )
                },
                onFailure = { err ->
                    _eventChannel.send(AuthUiEvent.ShowMessage(err.message ?: "Couldn't update notification preference."))
                }
            )
        }
    }

    fun deleteAccount() {
        viewModelScope.launch {
            _isBusy.value = true
            val res = authRepository.deleteAccount()
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _emailInput.value = ""
                    _passwordInput.value = ""
                    _usernameInput.value = ""
                    _displayNameStatus.value = null
                    _eventChannel.send(AuthUiEvent.ShowMessage("Your account and all associated data have been permanently deleted."))
                },
                onFailure = {
                    _eventChannel.send(AuthUiEvent.ShowMessage(friendlyAuthError(it, "Couldn't delete your account right now. Please try again.")))
                }
            )
        }
    }
}
