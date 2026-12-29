package com.shikhi.education.feature.exams

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Today
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.shikhi.education.R
import com.shikhi.education.core.bank.QuestionBank
import com.shikhi.education.core.common.Curriculum
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.localizedMarks
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.exam.ExamCalendar
import com.shikhi.education.core.exam.ExamRepository
import com.shikhi.education.core.exam.ExamResult
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.core.practice.PracticeMode
import com.shikhi.education.ui.navigation.PracticeRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TestSubject(val id: String, val name: String, val count: Int)

@HiltViewModel
class ExamsViewModel @Inject constructor(
    private val exams: ExamRepository,
    private val bank: QuestionBank,
    private val settings: SettingsRepository,
) : ViewModel() {
    val results: StateFlow<List<ExamResult>> = exams.results

    fun refresh() { viewModelScope.launch { exams.refreshResults() } }

    fun subjects(profile: UserProfile): List<TestSubject> =
        Curriculum.visibleSubjects(bank.subjects(profile.classLevel), profile.classLevel, profile.group)
            .map { TestSubject(it.id, it.name.resolve(settings.currentLanguage()), bank.questionCount(it.id)) }
            .filter { it.count > 0 }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExamsScreen(
    profile: UserProfile,
    onOpenExam: (String) -> Unit,
    onStartTest: (PracticeRoute) -> Unit,
    onLeaderboard: () -> Unit,
    onProgress: () -> Unit,
    viewModel: ExamsViewModel = hiltViewModel(),
) {
    val results by viewModel.results.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { if (results.isEmpty()) viewModel.refresh() }
    val now = System.currentTimeMillis()
    val daily = ExamCalendar.dailyExamId(now, profile.classLevel)
    val weekly = ExamCalendar.weeklyExamId(now, profile.classLevel)
    val subjects = viewModel.subjects(profile)
    var subject by rememberSaveable { mutableStateOf(subjects.firstOrNull()?.id) }
    var count by rememberSaveable { mutableIntStateOf(20) }
    var minutes by rememberSaveable { mutableIntStateOf(20) }
    var negative by rememberSaveable { mutableStateOf(false) }

    ScreenScaffold(title = stringResource(R.string.nav_exams)) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RankedCard(Icons.Outlined.Today, R.string.daily_challenge, R.string.daily_challenge_desc, results.firstOrNull { it.examId == daily }) { onOpenExam(daily) }
            RankedCard(Icons.Outlined.CalendarMonth, R.string.weekly_test, R.string.weekly_test_desc, results.firstOrNull { it.examId == weekly }) { onOpenExam(weekly) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onLeaderboard, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.EmojiEvents, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.leaderboard))
                }
                OutlinedButton(onClick = onProgress, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Outlined.Insights, contentDescription = null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.progress))
                }
            }

            if (subjects.isNotEmpty()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.custom_test), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.custom_test_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(stringResource(R.string.subject), style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            subjects.forEach { s -> FilterChip(selected = subject == s.id, onClick = { subject = s.id }, label = { Text(s.name) }) }
                        }
                        Text(stringResource(R.string.practice_count), style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(10, 20, 30, 50).forEach { c -> FilterChip(selected = count == c, onClick = { count = c }, label = { Text(localizedNumber(c)) }) }
                        }
                        Text(stringResource(R.string.time_minutes), style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(5, 10, 20, 30, 45).forEach { m -> FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text(localizedNumber(m)) }) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(stringResource(R.string.negative_marking), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = negative, onCheckedChange = { negative = it })
                        }
                        Button(
                            onClick = {
                                subject?.let { onStartTest(PracticeRoute("", it, PracticeMode.RANDOM.name, count, minutes * 60, if (negative) 0.25f else 0f)) }
                            },
                            enabled = subject != null,
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) { Text(stringResource(R.string.action_start_test)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankedCard(icon: ImageVector, title: Int, desc: Int, result: ExamResult?, onClick: () -> Unit) {
    ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                if (result == null) stringResource(R.string.exam_open) else "${localizedMarks(result.obtained)}/${localizedMarks(result.totalMarks)}",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}
