package com.shikhi.education.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.shikhi.education.core.data.AuthRepository
import com.shikhi.education.core.data.ProfileRepository
import com.shikhi.education.core.data.ProfileState
import com.shikhi.education.core.data.SessionUser
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.model.ThemeMode
import com.shikhi.education.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface SessionState {
    data object Loading : SessionState
    data object SignedOut : SessionState
    data class NeedsProfile(val user: SessionUser) : SessionState
    data class Ready(val user: SessionUser, val profile: UserProfile) : SessionState
    data class Error(val user: SessionUser) : SessionState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RootViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    profileRepository: ProfileRepository,
    private val studyRepository: com.shikhi.education.core.data.StudyRepository,
    private val examRepository: com.shikhi.education.core.exam.ExamRepository,
    private val accountRepository: com.shikhi.education.core.data.AccountRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val session: StateFlow<SessionState> = authRepository.sessionUser
        .flatMapLatest { user ->
            if (user == null) {
                flowOf(SessionState.SignedOut)
            } else {
                profileRepository.observeProfile(user.uid).map { state ->
                    when (state) {
                        ProfileState.Loading -> SessionState.Loading
                        ProfileState.Missing -> SessionState.NeedsProfile(user)
                        is ProfileState.Present -> SessionState.Ready(user, state.profile)
                        is ProfileState.Error -> SessionState.Error(user)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionState.Loading)

    init {
        // Upload any offline practice results once a profile is ready.
        viewModelScope.launch {
            session.collect {
                if (it is SessionState.Ready) {
                    studyRepository.syncPending()
                    if (examRepository.results.value.isEmpty()) examRepository.refreshResults()
                }
            }
        }
    }

    val themeMode: StateFlow<ThemeMode> = settingsRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    /** Secure logout: signs out and clears locally cached content. */
    fun signOut() {
        viewModelScope.launch {
            // Give unsynced practice results a last chance before the phone is cleared.
            kotlinx.coroutines.withTimeoutOrNull(5_000) { studyRepository.syncPending() }
            accountRepository.clearLocal()
            authRepository.signOut()
        }
    }
}
