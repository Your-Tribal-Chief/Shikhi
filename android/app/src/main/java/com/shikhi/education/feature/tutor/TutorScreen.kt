package com.shikhi.education.feature.tutor

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.ScreenScaffold

@Composable
fun TutorScreen() {
    ScreenScaffold(title = stringResource(R.string.nav_tutor)) { padding ->
        MessageState(
            icon = Icons.Outlined.AutoAwesome,
            title = stringResource(R.string.coming_soon),
            message = stringResource(R.string.tutor_soon_message),
            modifier = Modifier.padding(padding),
        )
    }
}
