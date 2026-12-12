package com.shikhi.education.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shikhi.education.core.common.Curriculum
import com.shikhi.education.core.common.ValidationError
import com.shikhi.education.core.common.Validators
import com.shikhi.education.core.data.AuthError
import com.shikhi.education.core.data.AuthException
import com.shikhi.education.core.data.AuthRepository
import com.shikhi.education.core.data.ProfileRepository
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.feature.onboarding.ProfileFormState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val emailError: ValidationError? = null,
    val passwordError: ValidationError? = null,
    val loading: Boolean = false,
    val authError: AuthError? = null,
    val resetSent: Boolean = false,
)

data class RegisterUiState(
    val email: String = "",
    val password: String = "",
    val confirm: String = "",
    val emailError: ValidationError? = null,
    val passwordError: ValidationError? = null,
    val confirmError: ValidationError? = null,
    val form: ProfileFormState = ProfileFormState(),
    val loading: Boolean = false,
    val authError: AuthError? = null,
)

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
) : ViewModel() {

    private val _login = MutableStateFlow(LoginUiState())
    val login: StateFlow<LoginUiState> = _login.asStateFlow()

    private val _register = MutableStateFlow(RegisterUiState())
    val register: StateFlow<RegisterUiState> = _register.asStateFlow()

    // ---------- login ----------
    fun onLoginEmail(v: String) = _login.update { it.copy(email = v, emailError = null, authError = null) }
    fun onLoginPassword(v: String) = _login.update { it.copy(password = v, passwordError = null, authError = null) }

    fun signIn() {
        val s = _login.value
        val emailError = Validators.email(s.email)
        val passwordError = Validators.passwordForLogin(s.password)
        if (emailError != null || passwordError != null) {
            _login.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        _login.update { it.copy(loading = true, authError = null) }
        viewModelScope.launch {
            val result = authRepository.signInWithEmail(s.email, s.password)
            _login.update { it.copy(loading = false, authError = result.authError()) }
        }
    }

    fun sendPasswordReset() {
        val s = _login.value
        val emailError = Validators.email(s.email)
        if (emailError != null) {
            _login.update { it.copy(emailError = emailError) }
            return
        }
        _login.update { it.copy(loading = true, authError = null) }
        viewModelScope.launch {
            val result = authRepository.sendPasswordReset(s.email)
            _login.update { it.copy(loading = false, authError = result.authError(), resetSent = result.isSuccess) }
        }
    }

    fun consumeResetSent() = _login.update { it.copy(resetSent = false) }

    fun signInWithGoogle(idTokenResult: Result<String>) {
        val token = idTokenResult.getOrElse { e ->
            val err = (e as? AuthException)?.error ?: AuthError.UNKNOWN
            if (err != AuthError.CANCELLED) _login.update { it.copy(authError = err) }
            return
        }
        _login.update { it.copy(loading = true, authError = null) }
        viewModelScope.launch {
            val result = authRepository.signInWithGoogleIdToken(token)
            _login.update { it.copy(loading = false, authError = result.authError()) }
        }
    }

    // ---------- register ----------
    fun onRegisterEmail(v: String) = _register.update { it.copy(email = v, emailError = null, authError = null) }
    fun onRegisterPassword(v: String) = _register.update { it.copy(password = v, passwordError = null) }
    fun onRegisterConfirm(v: String) = _register.update { it.copy(confirm = v, confirmError = null) }
    fun onRegisterForm(form: ProfileFormState) = _register.update { it.copy(form = form) }

    fun registerAccount() {
        val s = _register.value
        val emailError = Validators.email(s.email)
        val passwordError = Validators.password(s.password)
        val confirmError = Validators.confirmPassword(s.password, s.confirm)
        val form = s.form.validated()
        _register.update {
            it.copy(emailError = emailError, passwordError = passwordError, confirmError = confirmError, form = form)
        }
        if (emailError != null || passwordError != null || confirmError != null || form.hasErrors) return

        _register.update { it.copy(loading = true, authError = null) }
        viewModelScope.launch {
            val uidResult = authRepository.registerWithEmail(s.email, s.password)
            val uid = uidResult.getOrElse {
                _register.update { st -> st.copy(loading = false, authError = uidResult.authError()) }
                return@launch
            }
            // If this write fails the app shows the profile setup screen, so nothing is lost.
            profileRepository.createProfile(form.toProfile(uid, photoUrl = null))
            _register.update { it.copy(loading = false) }
        }
    }

    private fun Result<*>.authError(): AuthError? =
        exceptionOrNull()?.let { (it as? AuthException)?.error ?: AuthError.UNKNOWN }
}

/** Builds a profile from validated form input. */
fun ProfileFormState.toProfile(uid: String, photoUrl: String?): UserProfile {
    val level = classLevel ?: Curriculum.MIN_CLASS
    return UserProfile(
        uid = uid,
        fullName = fullName.trim(),
        displayName = displayName.trim().ifEmpty { Validators.suggestDisplayName(fullName) },
        classLevel = level,
        group = Curriculum.normalizeGroup(level, group),
        institution = institution.trim().ifEmpty { null },
        photoUrl = photoUrl,
        leaderboardOptIn = leaderboardOptIn,
        language = AppLanguage.BN,
    )
}
