package com.shikhi.education.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.LoadingState
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.feature.auth.AuthFlow
import com.shikhi.education.feature.onboarding.ProfileSetupScreen
import com.shikhi.education.ui.navigation.MainScaffold

@Composable
fun ShikhiRoot(session: SessionState, rootViewModel: RootViewModel) {
    when (session) {
        SessionState.Loading -> LoadingState()
        SessionState.SignedOut -> AuthFlow()
        is SessionState.NeedsProfile -> ProfileSetupScreen(
            sessionUser = session.user,
            onSignOut = rootViewModel::signOut,
        )
        is SessionState.Ready -> MainScaffold(
            profile = session.profile,
            onSignOut = rootViewModel::signOut,
        )
        is SessionState.Error -> MessageState(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(R.string.error_profile_load),
            message = stringResource(R.string.error_check_connection),
            actionLabel = stringResource(R.string.action_sign_out),
            onAction = rootViewModel::signOut,
        )
    }
}
