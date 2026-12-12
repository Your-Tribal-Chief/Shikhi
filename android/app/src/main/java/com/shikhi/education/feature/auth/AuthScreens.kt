package com.shikhi.education.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shikhi.education.R
import com.shikhi.education.core.common.ValidationError
import com.shikhi.education.core.data.AuthError
import com.shikhi.education.feature.onboarding.ProfileForm
import kotlinx.coroutines.launch

private enum class AuthPage { LOGIN, REGISTER }

@Composable
fun AuthFlow(viewModel: AuthViewModel = hiltViewModel()) {
    var page by rememberSaveable { mutableStateOf(AuthPage.LOGIN) }
    when (page) {
        AuthPage.LOGIN -> LoginScreen(viewModel, onRegister = { page = AuthPage.REGISTER })
        AuthPage.REGISTER -> RegisterScreen(viewModel, onLogin = { page = AuthPage.LOGIN })
    }
}

@Composable
private fun AuthContainer(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { content() }
    }
}

@Composable
private fun Brand() {
    Icon(
        Icons.AutoMirrored.Filled.MenuBook,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(56.dp),
    )
    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
    Text(
        stringResource(R.string.app_tagline),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
fun LoginScreen(viewModel: AuthViewModel, onRegister: () -> Unit) {
    val state by viewModel.login.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    AuthContainer {
        Spacer(Modifier.height(24.dp))
        Brand()
        Spacer(Modifier.height(32.dp))
        Text(stringResource(R.string.login_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        EmailField(state.email, viewModel::onLoginEmail, state.emailError)
        Spacer(Modifier.height(12.dp))
        PasswordField(
            value = state.password,
            onChange = viewModel::onLoginPassword,
            label = stringResource(R.string.field_password),
            error = state.passwordError,
            imeAction = ImeAction.Done,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = viewModel::sendPasswordReset, enabled = !state.loading) {
                Text(stringResource(R.string.forgot_password))
            }
        }
        if (state.resetSent) {
            Text(stringResource(R.string.reset_sent), color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
        }
        AuthErrorText(state.authError)
        Button(
            onClick = viewModel::signIn,
            enabled = !state.loading,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (state.loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.action_login))
        }
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            HorizontalDivider(Modifier.weight(1f))
            Text(stringResource(R.string.or), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
            HorizontalDivider(Modifier.weight(1f))
        }
        Spacer(Modifier.height(16.dp))
        OutlinedButton(
            onClick = { scope.launch { viewModel.signInWithGoogle(requestGoogleIdToken(context)) } },
            enabled = !state.loading,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.action_google)) }
        Spacer(Modifier.height(24.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.no_account), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onRegister) { Text(stringResource(R.string.action_register)) }
        }
    }
}

@Composable
fun RegisterScreen(viewModel: AuthViewModel, onLogin: () -> Unit) {
    val state by viewModel.register.collectAsStateWithLifecycle()
    AuthContainer {
        Brand()
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.register_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(16.dp))
        ProfileForm(state = state.form, onChange = viewModel::onRegisterForm)
        Spacer(Modifier.height(12.dp))
        EmailField(state.email, viewModel::onRegisterEmail, state.emailError)
        Spacer(Modifier.height(12.dp))
        PasswordField(
            value = state.password,
            onChange = viewModel::onRegisterPassword,
            label = stringResource(R.string.field_password),
            error = state.passwordError,
            supporting = stringResource(R.string.password_hint),
        )
        Spacer(Modifier.height(12.dp))
        PasswordField(
            value = state.confirm,
            onChange = viewModel::onRegisterConfirm,
            label = stringResource(R.string.field_confirm_password),
            error = state.confirmError,
            imeAction = ImeAction.Done,
        )
        Spacer(Modifier.height(16.dp))
        AuthErrorText(state.authError)
        Button(
            onClick = viewModel::registerAccount,
            enabled = !state.loading,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            if (state.loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            else Text(stringResource(R.string.action_create_account))
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.have_account), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onLogin) { Text(stringResource(R.string.action_login)) }
        }
    }
}

@Composable
private fun EmailField(value: String, onChange: (String) -> Unit, error: ValidationError?) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(R.string.field_email)) },
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null) {
            { Text(validationMessage(error)) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    error: ValidationError?,
    supporting: String? = null,
    imeAction: ImeAction = ImeAction.Next,
) {
    var visible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = if (error != null || supporting != null) {
            { Text(if (error != null) validationMessage(error) else supporting.orEmpty()) }
        } else {
            null
        },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(if (visible) R.string.hide_password else R.string.show_password),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AuthErrorText(error: AuthError?) {
    if (error == null || error == AuthError.CANCELLED) return
    val msg = stringResource(
        when (error) {
            AuthError.INVALID_CREDENTIALS -> R.string.auth_error_invalid
            AuthError.EMAIL_IN_USE -> R.string.auth_error_email_in_use
            AuthError.WEAK_PASSWORD -> R.string.auth_error_weak_password
            AuthError.NETWORK -> R.string.auth_error_network
            AuthError.TOO_MANY_REQUESTS -> R.string.auth_error_too_many
            else -> R.string.auth_error_unknown
        },
    )
    Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))
}

@Composable
fun validationMessage(error: ValidationError): String = stringResource(
    when (error) {
        ValidationError.REQUIRED -> R.string.v_required
        ValidationError.INVALID_EMAIL -> R.string.v_invalid_email
        ValidationError.PASSWORD_TOO_SHORT -> R.string.v_password_short
        ValidationError.PASSWORD_WEAK -> R.string.v_password_weak
        ValidationError.PASSWORD_MISMATCH -> R.string.v_password_mismatch
        ValidationError.TOO_SHORT -> R.string.v_too_short
        ValidationError.TOO_LONG -> R.string.v_too_long
        ValidationError.INVALID_CLASS -> R.string.v_invalid_class
        ValidationError.GROUP_REQUIRED -> R.string.v_group_required
        ValidationError.GROUP_NOT_ALLOWED -> R.string.v_group_not_allowed
    },
)
