package com.shikhi.education.feature.exams

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.ScreenScaffold

@Composable
fun ExamsScreen() {
    ScreenScaffold(title = stringResource(R.string.nav_exams)) { padding ->
        MessageState(
            icon = Icons.Outlined.Quiz,
            title = stringResource(R.string.coming_soon),
            message = stringResource(R.string.exams_soon_message),
            modifier = Modifier.padding(padding),
        )
    }
}
