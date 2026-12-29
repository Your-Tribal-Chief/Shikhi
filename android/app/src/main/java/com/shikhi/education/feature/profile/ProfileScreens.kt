package com.shikhi.education.feature.profile

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.shikhi.education.BuildConfig
import com.shikhi.education.core.data.AccountRepository
import com.shikhi.education.core.data.DeleteOutcome
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.exam.ExamRepository
import com.shikhi.education.core.notify.Notifications
import com.shikhi.education.core.stats.ProgressStats
import com.shikhi.education.core.tutor.TutorRepository
import com.shikhi.education.feature.progress.ProgressViewModel
import kotlin.math.roundToInt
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
    onOpenProgress: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onSignOut: () -> Unit,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val total = ProgressStats.summarize(activity.orEmpty())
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

            ElevatedCard(onClick = onOpenProgress, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(stringResource(R.string.profile_stats_title), style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (total.sessions == 0) stringResource(R.string.profile_stats_empty)
                        else stringResource(
                            R.string.profile_stats_summary, localizedNumber(total.sessions), localizedNumber(total.correct),
                            localizedNumber(total.incorrect), localizedNumber((total.accuracy ?: 0.0).roundToInt()),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ElevatedCard(Modifier.fillMaxWidth()) {
                Column {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.leaderboard)) },
                        leadingContent = { Icon(Icons.Outlined.EmojiEvents, contentDescription = null) },
                        modifier = Modifier.selectable(selected = false, onClick = onOpenLeaderboard, role = Role.Button),
                    )
                    HorizontalDivider()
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
    private val exams: ExamRepository,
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
            // Leaving the leaderboard also removes the name and points already shown there.
            if (result.isSuccess && original.leaderboardOptIn && !updated.leaderboardOptIn) runCatching { exams.leaveLeaderboards() }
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

data class SettingsUiState(val hasKey: Boolean = false, val deleting: Boolean = false, val deleteOutcome: DeleteOutcome? = null)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settings: SettingsRepository,
    private val tutor: TutorRepository,
    private val account: AccountRepository,
) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> =
        settings.themeMode.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)
    val showDrafts: StateFlow<Boolean> = settings.showDrafts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    val reminder: StateFlow<Boolean> = settings.reminderEnabled.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    private val _state = MutableStateFlow(SettingsUiState(hasKey = tutor.hasOwnKey()))
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    fun language(): AppLanguage = settings.currentLanguage()
    fun setTheme(mode: ThemeMode) { viewModelScope.launch { settings.setThemeMode(mode) } }
    fun setLanguage(language: AppLanguage) = settings.setLanguage(language)
    fun setShowDrafts(show: Boolean) { viewModelScope.launch { settings.setShowDrafts(show) } }
    fun setReminder(on: Boolean) { viewModelScope.launch { settings.setReminderEnabled(on) } }
    fun saveKey(key: String?) { tutor.saveOwnKey(key); _state.update { it.copy(hasKey = tutor.hasOwnKey()) } }

    fun deleteAccount() {
        _state.update { it.copy(deleting = true, deleteOutcome = null) }
        viewModelScope.launch {
            val outcome = account.delete()
            _state.update { it.copy(deleting = false, deleteOutcome = outcome) }
        }
    }
}

@Composable
fun SettingsScreen(profile: UserProfile, onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val theme by viewModel.themeMode.collectAsStateWithLifecycle()
    val drafts by viewModel.showDrafts.collectAsStateWithLifecycle()
    val reminder by viewModel.reminder.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val language = remember { viewModel.language() }
    val context = LocalContext.current
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var key by remember { mutableStateOf("") }

    fun turnOnReminder() { viewModel.setReminder(true); Notifications.enable(context, profile.classLevel) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) turnOnReminder() }

    ScreenScaffold(title = stringResource(R.string.settings_title), onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)) {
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
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SwitchRow(stringResource(R.string.reminder_setting), stringResource(R.string.reminder_setting_desc), reminder) { on ->
                when {
                    !on -> { viewModel.setReminder(false); Notifications.disable(context) }
                    Notifications.canPost(context) -> turnOnReminder()
                    Build.VERSION.SDK_INT >= 33 -> permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            SwitchRow(stringResource(R.string.drafts_setting), stringResource(R.string.drafts_setting_desc), drafts, viewModel::setShowDrafts)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SectionTitle(stringResource(R.string.own_key_title))
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.own_key_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (state.hasKey) {
                    Text(stringResource(R.string.own_key_saved), style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { viewModel.saveKey(null) }) { Text(stringResource(R.string.own_key_remove)) }
                } else {
                    OutlinedTextField(
                        value = key, onValueChange = { key = it.trim() }, singleLine = true,
                        label = { Text(stringResource(R.string.own_key_label)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(onClick = { viewModel.saveKey(key); key = "" }, enabled = key.length > 20) { Text(stringResource(R.string.action_save)) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionTitle(stringResource(R.string.about_title))
            Text(
                stringResource(R.string.about_text, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp),
            )
            when (state.deleteOutcome) {
                DeleteOutcome.NEEDS_RECENT_LOGIN -> R.string.delete_needs_login
                DeleteOutcome.FAILED -> R.string.delete_failed
                else -> null
            }?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
            TextButton(onClick = { confirmDelete = true }, enabled = !state.deleting, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(stringResource(R.string.delete_account)) },
        text = { Text(stringResource(R.string.delete_account_message)) },
        confirmButton = {
            TextButton(onClick = { confirmDelete = false; viewModel.deleteAccount() }) {
                Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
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
