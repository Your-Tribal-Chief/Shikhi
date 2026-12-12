package com.shikhi.education.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.shikhi.education.R
import com.shikhi.education.core.data.ProfileRepository
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.designsystem.InitialsAvatar
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.classLabel
import com.shikhi.education.core.designsystem.groupLabel
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.ThemeMode
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.feature.auth.toProfile
import com.shikhi.education.feature.onboarding.ProfileForm
import com.shikhi.education.feature.onboarding.ProfileFormState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Composable
fun ProfileScreen(
    profile: UserProfile,
    onEditProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
) {
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }

    ScreenScaffold(title = stringResource(R.string.nav_profile)) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                    InitialsAvatar(profile.displayName, size = 64.dp)
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text(profile.fullName, style = MaterialTheme.typography.titleLarge)
                        val classLine = buildList {
                            add(classLabel(profile.classLevel))
                            profile.group?.let { add(groupLabel(it)) }
                        }.joinToString(" · ")
                        Text(classLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        profile.institution?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.profile_stats_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.profile_stats_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.action_edit_profile)) },
                        leadingContent = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                        modifier = Modifier.selectable(selected = false, onClick = onEditProfile, role = Role.Button),
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.settings_title)) },
                        leadingContent = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                        modifier = Modifier.selectable(selected = false, onClick = onOpenSettings, role = Role.Button),
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.action_sign_out), color = MaterialTheme.colorScheme.error) },
                        leadingContent = { Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        modifier = Modifier.selectable(selected = false, onClick = { confirmSignOut = true }, role = Role.Button),
                    )
                }
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.sign_out_confirm_title)) },
            text = { Text(stringResource(R.string.sign_out_confirm_message)) },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text(stringResource(R.string.action_sign_out)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

// ---------- Edit profile ----------

data class EditProfileUiState(
    val form: ProfileFormState = ProfileFormState(),
    val saving: Boolean = false,
    val failed: Boolean = false,
    val saved: Boolean = false,
    val initialized: Boolean = false,
)

@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val profileRepository: ProfileRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(EditProfileUiState())
    val state: StateFlow<EditProfileUiState> = _state.asStateFlow()

    fun init(profile: UserProfile) {
        if (_state.value.initialized) return
        _state.update { it.copy(initialized = true, form = ProfileFormState.from(profile)) }
    }

    fun onForm(form: ProfileFormState) = _state.update { it.copy(form = form, failed = false) }

    fun save(original: UserProfile) {
        val form = _state.value.form.validated()
        _state.update { it.copy(form = form) }
        if (form.hasErrors) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val updated = form.toProfile(original.uid, original.photoUrl).copy(language = original.language)
            val result = profileRepository.updateProfile(updated)
            _state.update { it.copy(saving = false, failed = result.isFailure, saved = result.isSuccess) }
        }
    }
}

@Composable
fun EditProfileScreen(
    profile: UserProfile,
    onDone: () -> Unit,
    viewModel: EditProfileViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(profile.uid) { viewModel.init(profile) }
    LaunchedEffect(state.saved) { if (state.saved) onDone() }

    ScreenScaffold(title = stringResource(R.string.action_edit_profile), onBack = onDone) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            ProfileForm(state = state.form, onChange = viewModel::onForm)
            Spacer(Modifier.height(16.dp))
            if (state.failed) {
                Text(stringResource(R.string.error_save_failed), color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
            }
            Button(
                onClick = { viewModel.save(profile) },
                enabled = !state.saving,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (state.saving) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                else Text(stringResource(R.string.action_save))
            }
        }
    }
}

// ---------- Settings ----------

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> =
        settings.themeMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    fun language(): AppLanguage = settings.currentLanguage()
    fun setTheme(mode: ThemeMode) { viewModelScope.launch { settings.setThemeMode(mode) } }
    fun setLanguage(language: AppLanguage) = settings.setLanguage(language)
}

@Composable
fun SettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val theme by viewModel.themeMode.collectAsStateWithLifecycle()
    val language = remember { viewModel.language() }

    ScreenScaffold(title = stringResource(R.string.settings_title), onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
            SectionTitle(stringResource(R.string.settings_language))
            Column(Modifier.selectableGroup()) {
                RadioRow(stringResource(R.string.language_bn), language == AppLanguage.BN) { viewModel.setLanguage(AppLanguage.BN) }
                RadioRow(stringResource(R.string.language_en), language == AppLanguage.EN) { viewModel.setLanguage(AppLanguage.EN) }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.settings_theme))
            Column(Modifier.selectableGroup()) {
                RadioRow(stringResource(R.string.theme_system), theme == ThemeMode.SYSTEM) { viewModel.setTheme(ThemeMode.SYSTEM) }
                RadioRow(stringResource(R.string.theme_light), theme == ThemeMode.LIGHT) { viewModel.setTheme(ThemeMode.LIGHT) }
                RadioRow(stringResource(R.string.theme_dark), theme == ThemeMode.DARK) { viewModel.setTheme(ThemeMode.DARK) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
