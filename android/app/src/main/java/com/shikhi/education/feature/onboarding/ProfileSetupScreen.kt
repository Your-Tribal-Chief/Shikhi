package com.shikhi.education.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.shikhi.education.R
import com.shikhi.education.core.data.ProfileRepository
import com.shikhi.education.core.data.SessionUser
import com.shikhi.education.feature.auth.toProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ProfileSetupUiState(
    val form: ProfileFormState = ProfileFormState(),
    val saving: Boolean = false,
    val failed: Boolean = false,
    val initialized: Boolean = false,
)

@HiltViewModel
class ProfileSetupViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ProfileSetupUiState())
    val state: StateFlow<ProfileSetupUiState> = _state.asStateFlow()

    fun init(user: SessionUser) {
        if (_state.value.initialized) return
        val name = user.displayName.orEmpty()
        _state.update { it.copy(initialized = true, form = it.form.copy(fullName = name)) }
    }

    fun onForm(form: ProfileFormState) = _state.update { it.copy(form = form, failed = false) }

    fun save(user: SessionUser) {
        val form = _state.value.form.validated()
        _state.update { it.copy(form = form) }
        if (form.hasErrors) return
        _state.update { it.copy(saving = true, failed = false) }
        viewModelScope.launch {
            val result = profileRepository.createProfile(form.toProfile(user.uid, user.photoUrl))
            // On success the session observer switches to the main app automatically.
            _state.update { it.copy(saving = false, failed = result.isFailure) }
        }
    }
}

@Composable
fun ProfileSetupScreen(
    sessionUser: SessionUser,
    onSignOut: () -> Unit,
    viewModel: ProfileSetupViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(sessionUser.uid) { viewModel.init(sessionUser) }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.setup_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            ProfileForm(state = state.form, onChange = viewModel::onForm)
            Spacer(Modifier.height(16.dp))
            if (state.failed) {
                Text(stringResource(R.string.error_save_failed), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = { viewModel.save(sessionUser) },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (state.saving) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.action_continue))
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onSignOut, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.action_sign_out))
            }
        }
    }
}
