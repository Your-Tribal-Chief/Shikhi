package com.shikhi.education.feature.chapter

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import com.shikhi.education.core.designsystem.ErrorState
import com.shikhi.education.core.designsystem.LoadingState
import com.shikhi.education.core.designsystem.MarkdownText
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.OfflineBanner
import com.shikhi.education.core.designsystem.RichTextView
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.model.AppLanguage
import com.shikhi.education.core.model.ChapterBundle
import com.shikhi.education.core.model.WrittenQuestion
import com.shikhi.education.core.practice.PracticeEngine
import com.shikhi.education.core.practice.PracticeMode
import com.shikhi.education.core.practice.QuestionStat
import com.shikhi.education.ui.navigation.ChapterDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ChapterUiState(
    val bundle: ChapterBundle? = null,
    val loading: Boolean = true,
    val failed: Boolean = false,
    val stats: Map<String, QuestionStat> = emptyMap(),
    val language: AppLanguage = AppLanguage.BN,
)

@HiltViewModel
class ChapterDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: StudyRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    val route: ChapterDetailRoute = savedStateHandle.toRoute()
    private val status = MutableStateFlow(true to false) // loading, failed
    private val stats = MutableStateFlow<Map<String, QuestionStat>>(emptyMap())

    val state: StateFlow<ChapterUiState> =
        combine(repository.observeBundle(route.chapterId), status, stats) { bundle, (loading, failed), st ->
            ChapterUiState(bundle, loading, failed, st, settings.currentLanguage())
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ChapterUiState())

    init { refresh() }

    fun refresh() {
        status.value = true to false
        viewModelScope.launch {
            val result = repository.refreshBundle(route.chapterId)
            status.value = false to result.isFailure
            reloadStats()
        }
    }

    fun reloadStats() {
        viewModelScope.launch { stats.value = repository.stats(route.chapterId) }
    }
}

private enum class ChapterTab(val label: Int) { LESSON(R.string.tab_lesson), MCQ(R.string.tab_mcq), WRITTEN(R.string.tab_written) }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ChapterDetailScreen(
    onBack: () -> Unit,
    onStartPractice: (mode: PracticeMode, count: Int) -> Unit,
    onOpenWritten: (questionId: String) -> Unit,
    viewModel: ChapterDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(ChapterTab.MCQ) }
    LaunchedEffect(Unit) { viewModel.reloadStats() }

    ScreenScaffold(title = viewModel.route.title, onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = tab.ordinal) {
                ChapterTab.entries.forEach { t ->
                    Tab(selected = tab == t, onClick = { tab = t }, text = { Text(stringResource(t.label)) })
                }
            }
            val bundle = state.bundle
            if (state.failed && bundle != null) OfflineBanner()
            if (bundle != null && bundle.hasDrafts()) {
                Text(
                    stringResource(R.string.draft_banner),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            when {
                bundle == null && state.loading -> LoadingState()
                bundle == null -> ErrorState(stringResource(R.string.error_check_connection), onRetry = viewModel::refresh)
                tab == ChapterTab.LESSON -> LessonTab(bundle, state.language)
                tab == ChapterTab.MCQ -> McqTab(bundle, state.stats, onStartPractice)
                else -> WrittenTab(bundle, state.language, onOpenWritten)
            }
        }
    }
}

@Composable
private fun LessonTab(bundle: ChapterBundle, language: AppLanguage) {
    if (bundle.topics.isEmpty()) {
        MessageState(Icons.AutoMirrored.Outlined.Notes, stringResource(R.string.lesson_empty))
        return
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        bundle.topics.forEach { topic ->
            Text(topic.title.resolve(language), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            MarkdownText(topic.material.resolve(language))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun McqTab(
    bundle: ChapterBundle,
    stats: Map<String, QuestionStat>,
    onStart: (PracticeMode, Int) -> Unit,
) {
    if (bundle.mcq.isEmpty()) {
        MessageState(Icons.Outlined.Inventory2, stringResource(R.string.mcq_empty))
        return
    }
    var mode by rememberSaveable { mutableStateOf(PracticeMode.RANDOM) }
    var count by rememberSaveable { mutableIntStateOf(10) }
    val available = PracticeEngine.eligible(bundle.mcq, stats, mode).size
    val attempted = bundle.mcq.count { (stats[it.id]?.attempts ?: 0) > 0 }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    stringResource(R.string.mcq_bank_summary, localizedNumber(bundle.mcq.size), localizedNumber(attempted)),
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.padding(4.dp))
                    Text(
                        stringResource(R.string.practice_unverified_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Text(stringResource(R.string.practice_mode), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PracticeMode.entries.forEach { m ->
                FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(stringResource(modeLabel(m))) })
            }
        }
        if (mode != PracticeMode.ALL) {
            Text(stringResource(R.string.practice_count), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 10, 20, 30).forEach { c ->
                    FilterChip(selected = count == c, onClick = { count = c }, label = { Text(localizedNumber(c)) })
                }
            }
        }
        Text(
            stringResource(R.string.practice_available, localizedNumber(available)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = { onStart(mode, count) },
            enabled = available > 0,
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) { Text(stringResource(R.string.action_start_practice)) }
    }
}

fun modeLabel(mode: PracticeMode): Int = when (mode) {
    PracticeMode.RANDOM -> R.string.mode_random
    PracticeMode.NEW -> R.string.mode_new
    PracticeMode.INCORRECT -> R.string.mode_incorrect
    PracticeMode.ALL -> R.string.mode_all
    PracticeMode.IMPORTANT -> R.string.mode_important
    PracticeMode.REVISION -> R.string.mode_revision
}

fun writtenTypeLabel(qType: String): Int = when (qType) {
    "knowledge" -> R.string.wq_knowledge
    "comprehension" -> R.string.wq_comprehension
    "application" -> R.string.wq_application
    "higher_order" -> R.string.wq_higher_order
    "creative" -> R.string.wq_creative
    "broad" -> R.string.wq_broad
    else -> R.string.wq_short
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WrittenTab(bundle: ChapterBundle, language: AppLanguage, onOpen: (String) -> Unit) {
    if (bundle.written.isEmpty()) {
        MessageState(Icons.AutoMirrored.Outlined.Notes, stringResource(R.string.written_empty))
        return
    }
    val types = bundle.written.map { it.qType }.distinct()
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val items: List<WrittenQuestion> = bundle.written.filter { filter == null || it.qType == filter }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text(stringResource(R.string.filter_all)) })
                types.forEach { t ->
                    FilterChip(selected = filter == t, onClick = { filter = t }, label = { Text(stringResource(writtenTypeLabel(t))) })
                }
            }
        }
        items(items, key = { it.id }) { q ->
            Card(
                onClick = { onOpen(q.id) },
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { onOpen(q.id) }, label = { Text(stringResource(writtenTypeLabel(q.qType))) })
                        AssistChip(onClick = { onOpen(q.id) }, label = { Text(stringResource(R.string.marks_label, localizedNumber(q.marks.toInt()))) })
                    }
                    RichTextView(
                        (q.stimulus ?: q.question).resolve(language),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 3,
                    )
                }
            }
        }
    }
}

private fun ChapterBundle.hasDrafts() = mcq.any { it.origin == "draft" } || written.any { it.draft } || topics.any { it.draft }
