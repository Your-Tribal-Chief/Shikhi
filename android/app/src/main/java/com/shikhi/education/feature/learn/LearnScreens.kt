package com.shikhi.education.feature.learn

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.ErrorState
import com.shikhi.education.core.designsystem.LoadingState
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.OfflineBanner
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.classLabel
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.model.UserProfile
import kotlinx.coroutines.launch

@Composable
fun SubjectListScreen(
    profile: UserProfile,
    onSubjectClick: (subjectId: String, subjectName: String) -> Unit,
    viewModel: SubjectListViewModel = hiltViewModel(),
) {
    LaunchedEffect(profile.classLevel, profile.group) { viewModel.load(profile.classLevel, profile.group) }
    val state by viewModel.state.collectAsStateWithLifecycle()

    ScreenScaffold(
        title = stringResource(R.string.learn_title, classLabel(profile.classLevel)),
        actions = {
            IconButton(onClick = viewModel::refresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.action_refresh))
            }
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.showOfflineBanner) OfflineBanner()
            when {
                state.showLoading -> LoadingState()
                state.showError -> ErrorState(stringResource(R.string.error_check_connection), onRetry = viewModel::refresh)
                state.showEmpty -> MessageState(
                    icon = Icons.Outlined.Inventory2,
                    title = stringResource(R.string.learn_empty_title),
                    message = stringResource(R.string.learn_empty_message),
                )
                else -> LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(state.items, key = { it.id }) { subject ->
                        val name = subject.name.resolve(state.language)
                        Card(
                            onClick = { onSubjectClick(subject.id, name) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        ) {
                            ListItem(
                                headlineContent = { Text(name, style = MaterialTheme.typography.titleMedium) },
                                supportingContent = {
                                    val count = viewModel.questionCount(subject.id)
                                    Text(
                                        if (count > 0) stringResource(R.string.subject_question_count, localizedNumber(count))
                                        else stringResource(R.string.chapter_content_soon_short),
                                    )
                                },
                                leadingContent = { SubjectBadge(name) },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectBadge(name: String) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
fun ChapterListScreen(
    subjectName: String,
    onBack: () -> Unit,
    onChapterClick: (chapterId: String, title: String) -> Unit,
    viewModel: ChapterListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val comingSoon = stringResource(R.string.chapter_content_soon)

    ScreenScaffold(title = subjectName, onBack = onBack) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                if (state.showOfflineBanner) OfflineBanner()
                when {
                    state.showLoading -> LoadingState()
                    state.showError -> ErrorState(stringResource(R.string.error_check_connection), onRetry = viewModel::refresh)
                    state.showEmpty -> MessageState(
                        icon = Icons.Outlined.Inventory2,
                        title = stringResource(R.string.chapters_empty_title),
                        message = stringResource(R.string.learn_empty_message),
                    )
                    else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp)) {
                        items(state.items, key = { it.id }) { chapter ->
                            val title = chapter.title.resolve(state.language)
                            val hasContent = chapter.mcqCount + chapter.writtenCount > 0 || chapter.bundleVersion != null
                            ListItem(
                                headlineContent = { Text(title) },
                                supportingContent = {
                                    Text(
                                        if (chapter.number == 0) {
                                            stringResource(R.string.subject_question_count, localizedNumber(chapter.mcqCount))
                                        } else if (chapter.mcqCount + chapter.writtenCount > 0) {
                                            stringResource(
                                                R.string.chapter_counts,
                                                localizedNumber(chapter.mcqCount),
                                                localizedNumber(chapter.writtenCount),
                                            )
                                        } else {
                                            stringResource(R.string.chapter_content_soon_short)
                                        },
                                    )
                                },
                                overlineContent = {
                                    Text(
                                        if (chapter.number > 0) stringResource(R.string.chapter_number, localizedNumber(chapter.number))
                                        else stringResource(R.string.practice_set),
                                    )
                                },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                                // Chapter detail (topics, MCQ, written questions) arrives with the content module.
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .clickable {
                                        if (hasContent) onChapterClick(chapter.id, title)
                                        else scope.launch { snackbar.showSnackbar(comingSoon) }
                                    },
                            )
                        }
                    }
                }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
    }
}
