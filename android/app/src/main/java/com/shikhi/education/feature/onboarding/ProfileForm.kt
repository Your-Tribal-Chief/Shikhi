package com.shikhi.education.feature.onboarding

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.shikhi.education.R
import com.shikhi.education.core.common.Curriculum
import com.shikhi.education.core.common.ValidationError
import com.shikhi.education.core.common.Validators
import com.shikhi.education.core.designsystem.ClassPicker
import com.shikhi.education.core.designsystem.GroupPicker
import com.shikhi.education.core.model.StudentGroup
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.feature.auth.validationMessage

/** Editable profile fields shared by registration, profile setup and profile editing. */
data class ProfileFormState(
    val fullName: String = "",
    val displayName: String = "",
    val classLevel: Int? = null,
    val group: StudentGroup? = null,
    val institution: String = "",
    val leaderboardOptIn: Boolean = true,
    val fullNameError: ValidationError? = null,
    val displayNameError: ValidationError? = null,
    val classError: ValidationError? = null,
    val groupError: ValidationError? = null,
    val institutionError: ValidationError? = null,
) {
    val hasErrors: Boolean
        get() = listOf(fullNameError, displayNameError, classError, groupError, institutionError).any { it != null }

    /** Returns a copy with every field validated (display name falls back to a suggestion). */
    fun validated(): ProfileFormState {
        val display = displayName.ifBlank { Validators.suggestDisplayName(fullName) }
        val normalizedGroup = classLevel?.let { Curriculum.normalizeGroup(it, group) } ?: group
        return copy(
            displayName = display,
            group = normalizedGroup,
            fullNameError = Validators.fullName(fullName),
            displayNameError = Validators.displayName(display),
            classError = Validators.classLevel(classLevel),
            groupError = Validators.group(classLevel, normalizedGroup),
            institutionError = Validators.institution(institution),
        )
    }

    companion object {
        fun from(profile: UserProfile) = ProfileFormState(
            fullName = profile.fullName,
            displayName = profile.displayName,
            classLevel = profile.classLevel,
            group = profile.group,
            institution = profile.institution.orEmpty(),
            leaderboardOptIn = profile.leaderboardOptIn,
        )
    }
}

@Composable
fun ProfileForm(
    state: ProfileFormState,
    onChange: (ProfileFormState) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = state.fullName,
            onValueChange = { onChange(state.copy(fullName = it, fullNameError = null)) },
            label = { Text(stringResource(R.string.field_full_name)) },
            singleLine = true,
            isError = state.fullNameError != null,
            supportingText = errorText(state.fullNameError),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = state.displayName,
            onValueChange = { onChange(state.copy(displayName = it, displayNameError = null)) },
            label = { Text(stringResource(R.string.field_display_name)) },
            singleLine = true,
            isError = state.displayNameError != null,
            supportingText = if (state.displayNameError != null) {
                { Text(validationMessage(state.displayNameError)) }
            } else {
                { Text(stringResource(R.string.display_name_hint)) }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.field_class), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(4.dp))
        ClassPicker(
            selected = state.classLevel,
            onSelect = { level ->
                onChange(
                    state.copy(
                        classLevel = level,
                        group = Curriculum.normalizeGroup(level, state.group),
                        classError = null,
                        groupError = null,
                    ),
                )
            },
        )
        FieldError(state.classError)
        val level = state.classLevel
        if (level != null && Curriculum.requiresGroup(level)) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.field_group), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            GroupPicker(selected = state.group, onSelect = { onChange(state.copy(group = it, groupError = null)) })
            FieldError(state.groupError)
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = state.institution,
            onValueChange = { onChange(state.copy(institution = it, institutionError = null)) },
            label = { Text(stringResource(R.string.field_institution)) },
            singleLine = true,
            isError = state.institutionError != null,
            supportingText = errorText(state.institutionError),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.leaderboard_opt_in), style = MaterialTheme.typography.bodyLarge)
                Text(
                    stringResource(R.string.leaderboard_opt_in_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.leaderboardOptIn, onCheckedChange = { onChange(state.copy(leaderboardOptIn = it)) })
        }
    }
}

private fun errorText(error: ValidationError?): (@Composable () -> Unit)? =
    if (error == null) null else { { Text(validationMessage(error)) } }

@Composable
private fun FieldError(error: ValidationError?) {
    if (error != null) {
        Text(validationMessage(error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
}
