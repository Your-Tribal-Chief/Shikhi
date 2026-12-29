package com.shikhi.education.feature.exams

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.TimerOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.ErrorState
import com.shikhi.education.core.designsystem.LoadingState
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.localizedMarks
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.exam.ExamPaper
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.feature.practice.AnsweringContent
import com.shikhi.education.feature.practice.QuestionGrid
import com.shikhi.education.feature.practice.ResultContent
import com.shikhi.education.feature.practice.SessionTimer

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExamScreen(
    profile: UserProfile,
    onClose: () -> Unit,
    onExplain: () -> Unit,
    onLeaderboard: () -> Unit,
    viewModel: ExamViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load(profile) }
    var confirmSubmit by rememberSaveable { mutableStateOf(false) }
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    var showGrid by rememberSaveable { mutableStateOf(false) }
    val answering = state.phase == ExamPhase.ANSWERING
    BackHandler(enabled = answering || state.phase == ExamPhase.SUBMITTING) { if (answering) confirmExit = true }

    ScreenScaffold(
        title = state.paper?.title?.resolve(profile.language) ?: stringResource(R.string.nav_exams),
        onBack = { if (answering) confirmExit = true else if (state.phase != ExamPhase.SUBMITTING) onClose() },
        actions = {
            if (answering) {
                SessionTimer(state.session.startedAt, state.session.limitSec)
                IconButton(onClick = { showGrid = true }) {
                    Icon(Icons.Outlined.GridView, contentDescription = stringResource(R.string.question_navigator))
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (state.phase) {
                ExamPhase.LOADING, ExamPhase.SUBMITTING -> LoadingState()
                ExamPhase.UNAVAILABLE -> MessageState(Icons.Outlined.EventBusy, stringResource(R.string.exam_unavailable))
                ExamPhase.EXPIRED -> MessageState(Icons.Outlined.TimerOff, stringResource(R.string.exam_expired), stringResource(R.string.exam_expired_message))
                ExamPhase.ERROR -> ErrorState(stringResource(R.string.error_check_connection), onRetry = { viewModel.load(profile) })
                ExamPhase.SUBMIT_FAILED -> MessageState(
                    Icons.Outlined.CloudOff, stringResource(R.string.submit_failed), stringResource(R.string.submit_failed_message),
                    actionLabel = stringResource(R.string.action_submit_again), onAction = viewModel::submit,
                )
                ExamPhase.INTRO -> Intro(state.paper!!, state.busy, viewModel::start)
                ExamPhase.ANSWERING -> AnsweringContent(
                    state = state.session, onChoose = viewModel::choose, onMark = viewModel::mark,
                    onGoTo = viewModel::goTo, onSubmit = { confirmSubmit = true },
                )
                ExamPhase.RESULT -> ResultContent(
                    state = state.session,
                    note = stringResource(R.string.exam_verified_note),
                    onClose = onClose,
                    onExplain = { viewModel.explain(it); onExplain() },
                    showReview = state.reviewOpen,
                    header = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onLeaderboard, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_leaderboard)) }
                            if (!state.reviewOpen) Text(stringResource(R.string.review_later), style = MaterialTheme.typography.bodyMedium)
                        }
                    },
                )
            }
        }
    }

    if (confirmSubmit) {
        val left = state.session.unansweredCount
        AlertDialog(
            onDismissRequest = { confirmSubmit = false },
            title = { Text(stringResource(R.string.submit_confirm_title)) },
            text = {
                Text(
                    if (left > 0) stringResource(R.string.submit_confirm_unanswered, localizedNumber(left))
                    else stringResource(R.string.submit_confirm_all_answered),
                )
            },
            confirmButton = { TextButton(onClick = { confirmSubmit = false; viewModel.submit() }) { Text(stringResource(R.string.action_submit)) } },
            dismissButton = { TextButton(onClick = { confirmSubmit = false }) { Text(stringResource(R.string.action_keep_answering)) } },
        )
    }
    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(stringResource(R.string.exit_exam_title)) },
            text = { Text(stringResource(R.string.exit_exam_message)) },
            confirmButton = { TextButton(onClick = { confirmExit = false; onClose() }) { Text(stringResource(R.string.action_exit)) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(stringResource(R.string.action_keep_answering)) } },
        )
    }
    if (showGrid && answering) {
        ModalBottomSheet(onDismissRequest = { showGrid = false }) {
            QuestionGrid(state.session, onPick = { viewModel.goTo(it); showGrid = false })
        }
    }
}

@Composable
private fun Intro(paper: ExamPaper, busy: Boolean, onStart: () -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.exam_questions, localizedNumber(paper.questions.size)), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.exam_minutes, localizedNumber(paper.durationSec / 60)), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.exam_marks, localizedMarks(paper.questions.size * paper.marksPerQuestion)), style = MaterialTheme.typography.titleMedium)
            }
        }
        Text(stringResource(R.string.exam_rules), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onStart, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(stringResource(R.string.action_start_exam))
        }
    }
}
