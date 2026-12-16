package com.shikhi.education.feature.practice

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.shikhi.education.R
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.data.StudyRepository
import com.shikhi.education.core.designsystem.LoadingState
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.RichTextView
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.practice.PracticeEngine
import com.shikhi.education.core.practice.PracticeMode
import com.shikhi.education.core.practice.PracticeScore
import com.shikhi.education.core.practice.SessionQuestion
import com.shikhi.education.feature.chapter.modeLabel
import com.shikhi.education.ui.navigation.PracticeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

enum class PracticePhase { LOADING, EMPTY, ANSWERING, RESULT }

data class PracticeUiState(
    val phase: PracticePhase = PracticePhase.LOADING,
    val questions: List<SessionQuestion> = emptyList(),
    /** questionId -> chosen original option key */
    val answers: Map<String, String> = emptyMap(),
    val marked: Set<String> = emptySet(),
    val current: Int = 0,
    val startedAt: Long = 0L,
    val durationSec: Int = 0,
    val score: PracticeScore? = null,
    val language: AppLanguage = AppLanguage.BN,
) {
    val unansweredCount: Int get() = questions.count { it.mcq.id !in answers }
}

@HiltViewModel
class PracticeViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: StudyRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val route: PracticeRoute = savedStateHandle.toRoute()
    private val mode = runCatching { PracticeMode.valueOf(route.mode) }.getOrDefault(PracticeMode.RANDOM)
    private val _state = MutableStateFlow(PracticeUiState())
    val state: StateFlow<PracticeUiState> = _state.asStateFlow()

    init {
        // The session (selection + option order) is generated exactly once per attempt.
        viewModelScope.launch {
            val bundle = repository.bundle(route.chapterId)
            val stats = repository.stats(route.chapterId)
            val recent = stats.filterValues { System.currentTimeMillis() - it.lastAnsweredAt < RECENT_MS }.keys
            val selected = bundle?.let { PracticeEngine.select(it.mcq, stats, mode, route.count, recent) }.orEmpty()
            val session = PracticeEngine.buildSession(selected)
            _state.value = PracticeUiState(
                phase = if (session.isEmpty()) PracticePhase.EMPTY else PracticePhase.ANSWERING,
                questions = session,
                startedAt = System.currentTimeMillis(),
                language = settings.currentLanguage(),
            )
        }
    }

    fun choose(questionId: String, key: String) {
        if (_state.value.phase != PracticePhase.ANSWERING) return
        _state.update { it.copy(answers = it.answers + (questionId to key)) }
    }

    fun toggleMark(questionId: String) = _state.update {
        it.copy(marked = if (questionId in it.marked) it.marked - questionId else it.marked + questionId)
    }

    fun goTo(index: Int) = _state.update { it.copy(current = index.coerceIn(0, (it.questions.size - 1).coerceAtLeast(0))) }

    fun submit() {
        val s = _state.value
        if (s.phase != PracticePhase.ANSWERING) return
        val score = PracticeEngine.grade(s.questions, s.answers)
        val duration = ((System.currentTimeMillis() - s.startedAt) / 1000).toInt()
        _state.update { it.copy(phase = PracticePhase.RESULT, score = score, durationSec = duration) }
        viewModelScope.launch {
            val previous = repository.stats(route.chapterId)
            val updated = PracticeEngine.updatedStats(previous, score, System.currentTimeMillis())
            repository.savePractice(route.subjectId, route.chapterId, mode, score, duration, updated)
        }
    }

    private companion object {
        const val RECENT_MS = 30 * 60 * 1000L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PracticeScreen(onClose: () -> Unit, viewModel: PracticeViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmSubmit by rememberSaveable { mutableStateOf(false) }
    var confirmExit by rememberSaveable { mutableStateOf(false) }
    var showGrid by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = state.phase == PracticePhase.ANSWERING) { confirmExit = true }

    ScreenScaffold(
        title = stringResource(modeLabel(runCatching { PracticeMode.valueOf(viewModel.route.mode) }.getOrDefault(PracticeMode.RANDOM))),
        onBack = { if (state.phase == PracticePhase.ANSWERING) confirmExit = true else onClose() },
        actions = {
            if (state.phase == PracticePhase.ANSWERING) {
                ElapsedTimer(state.startedAt)
                IconButton(onClick = { showGrid = true }) {
                    Icon(Icons.Outlined.GridView, contentDescription = stringResource(R.string.question_navigator))
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            when (state.phase) {
                PracticePhase.LOADING -> LoadingState()
                PracticePhase.EMPTY -> MessageState(Icons.Outlined.Inventory2, stringResource(R.string.practice_no_questions))
                PracticePhase.ANSWERING -> AnsweringContent(
                    state = state,
                    onChoose = viewModel::choose,
                    onMark = viewModel::toggleMark,
                    onGoTo = viewModel::goTo,
                    onSubmit = { confirmSubmit = true },
                )
                PracticePhase.RESULT -> ResultContent(state, onClose)
            }
        }
    }

    if (confirmSubmit) {
        AlertDialog(
            onDismissRequest = { confirmSubmit = false },
            title = { Text(stringResource(R.string.submit_confirm_title)) },
            text = {
                Text(
                    if (state.unansweredCount > 0) stringResource(R.string.submit_confirm_unanswered, localizedNumber(state.unansweredCount))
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
            title = { Text(stringResource(R.string.exit_practice_title)) },
            text = { Text(stringResource(R.string.exit_practice_message)) },
            confirmButton = { TextButton(onClick = { confirmExit = false; onClose() }) { Text(stringResource(R.string.action_exit)) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(stringResource(R.string.action_keep_answering)) } },
        )
    }
    if (showGrid) {
        ModalBottomSheet(onDismissRequest = { showGrid = false }) {
            QuestionGrid(state, onPick = { viewModel.goTo(it); showGrid = false })
        }
    }
}

@Composable
private fun ElapsedTimer(startedAt: Long) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAt) {
        while (true) { now = System.currentTimeMillis(); delay(1000) }
    }
    val sec = ((now - startedAt) / 1000).coerceAtLeast(0)
    Text(
        "${localizedNumber((sec / 60).toInt())}:${localizedNumber((sec % 60).toInt()).padStart(2, localizedNumber(0).first())}",
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
}

@Composable
private fun AnsweringContent(
    state: PracticeUiState,
    onChoose: (String, String) -> Unit,
    onMark: (String) -> Unit,
    onGoTo: (Int) -> Unit,
    onSubmit: () -> Unit,
) {
    val q = state.questions[state.current]
    val chosen = state.answers[q.mcq.id]
    Column(Modifier.fillMaxSize()) {
        LinearProgressIndicator(
            progress = { state.answers.size.toFloat() / state.questions.size },
            modifier = Modifier.fillMaxWidth(),
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.question_x_of_y, localizedNumber(state.current + 1), localizedNumber(state.questions.size)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                val marked = q.mcq.id in state.marked
                TextButton(onClick = { onMark(q.mcq.id) }) {
                    Icon(if (marked) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder, contentDescription = null)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(if (marked) R.string.marked_for_review else R.string.mark_for_review))
                }
            }
            RichTextView(q.mcq.text.resolve(state.language), style = MaterialTheme.typography.titleMedium)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                q.displayOrder.forEachIndexed { i, key ->
                    val option = q.mcq.options.first { it.key == key }
                    OptionCard(
                        label = optionLabel(i),
                        text = option.text.resolve(state.language),
                        selected = chosen == key,
                        onClick = { onChoose(q.mcq.id, key) },
                    )
                }
            }
        }
        Surface(tonalElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onGoTo(state.current - 1) }, enabled = state.current > 0, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.action_previous))
                }
                if (state.current < state.questions.size - 1) {
                    FilledTonalButton(onClick = { onGoTo(state.current + 1) }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.action_next))
                    }
                } else {
                    Button(onClick = onSubmit, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.action_submit)) }
                }
            }
        }
    }
}

@Composable
fun optionLabel(index: Int): String = stringResource(
    when (index) { 0 -> R.string.opt_a; 1 -> R.string.opt_b; 2 -> R.string.opt_c; 3 -> R.string.opt_d; 4 -> R.string.opt_e; else -> R.string.opt_f },
)

@Composable
private fun OptionCard(
    label: String,
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    resultColor: Color? = null,
) {
    val border = when {
        resultColor != null -> BorderStroke(2.dp, resultColor)
        selected -> BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }
    OutlinedCard(
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(32.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        label,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            RichTextView(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuestionGrid(state: PracticeUiState, onPick: (Int) -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Text(stringResource(R.string.question_navigator), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.answered_count, localizedNumber(state.answers.size), localizedNumber(state.questions.size)),
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.questions.forEachIndexed { i, q ->
                val answered = q.mcq.id in state.answers
                val marked = q.mcq.id in state.marked
                Surface(
                    onClick = { onPick(i) },
                    shape = CircleShape,
                    color = when {
                        marked -> MaterialTheme.colorScheme.tertiaryContainer
                        answered -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    border = if (i == state.current) BorderStroke(2.dp, MaterialTheme.colorScheme.onSurface) else null,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            localizedNumber(i + 1),
                            color = if (answered && !marked) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private val CorrectColor = Color(0xFF2E7D32)

@Composable
private fun ResultContent(state: PracticeUiState, onClose: () -> Unit) {
    val score = state.score ?: return
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ElevatedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.result_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${localizedNumber(score.obtained.roundToInt())} / ${localizedNumber(score.totalMarks.roundToInt())}",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        Stat(stringResource(R.string.stat_correct), localizedNumber(score.correct))
                        Stat(stringResource(R.string.stat_incorrect), localizedNumber(score.incorrect))
                        Stat(stringResource(R.string.stat_unanswered), localizedNumber(score.unanswered))
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                        Stat(stringResource(R.string.stat_accuracy), "${localizedNumber(score.accuracy.roundToInt())}%")
                        Stat(
                            stringResource(R.string.stat_time),
                            stringResource(R.string.minutes_seconds, localizedNumber(state.durationSec / 60), localizedNumber(state.durationSec % 60)),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.practice_unverified_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        item { Text(stringResource(R.string.review_answers), style = MaterialTheme.typography.titleMedium) }
        itemsIndexed(score.outcomes, key = { _, o -> o.question.mcq.id }) { i, outcome ->
            val q = outcome.question
            OutlinedCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (outcome.correct) Icons.Outlined.CheckCircle else Icons.Outlined.Close,
                            contentDescription = null,
                            tint = if (outcome.correct) CorrectColor else MaterialTheme.colorScheme.error,
                        )
                        Spacer(Modifier.width(8.dp))
                        RichTextView(
                            "${localizedNumber(i + 1)}. ${q.mcq.text.resolve(state.language)}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    q.displayOrder.forEachIndexed { idx, key ->
                        val opt = q.mcq.options.first { it.key == key }
                        val isCorrect = key == q.mcq.correctOption
                        val isChosen = key == outcome.chosenKey
                        RichTextView(
                            "${optionLabel(idx)}. ${opt.text.resolve(state.language)}" +
                                when {
                                    isCorrect -> "  ✓"
                                    isChosen -> "  ✗"
                                    else -> ""
                                },
                            color = when {
                                isCorrect -> CorrectColor
                                isChosen -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (!outcome.answered) {
                        Text(stringResource(R.string.not_answered), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    q.mcq.explanation?.let {
                        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
                            RichTextView(
                                stringResource(R.string.explanation_prefix) + " " + it.resolve(state.language),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                }
            }
        }
        item {
            Button(onClick = onClose, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.action_done)) }
        }
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
