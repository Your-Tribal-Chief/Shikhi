package com.shikhi.education.feature.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.LabeledChip
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.localizedMarks
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.exam.ExamCalendar
import com.shikhi.education.core.stats.Activity
import com.shikhi.education.core.stats.Insight
import com.shikhi.education.core.stats.Period
import com.shikhi.education.core.stats.ProgressStats
import com.shikhi.education.core.stats.StatsRepository
import com.shikhi.education.core.stats.Summary
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.text.SimpleDateFormat
import java.util.Date
import java.util.TimeZone
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

@HiltViewModel
class ProgressViewModel @Inject constructor(private val stats: StatsRepository) : ViewModel() {
    val activity: StateFlow<List<Activity>?> = stats.activity.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun subjectName(id: String) = stats.subjectName(id)
}

private val periodLabels = mapOf(
    Period.TODAY to R.string.board_today, Period.YESTERDAY to R.string.period_yesterday, Period.WEEK to R.string.period_7,
    Period.MONTH_30 to R.string.period_30, Period.THIS_MONTH to R.string.board_month, Period.ALL to R.string.board_all,
)

@Composable
private fun formatTime(ms: Long, pattern: String): String {
    val locale = LocalConfiguration.current.locales[0]
    return SimpleDateFormat(pattern, locale).apply { timeZone = TimeZone.getTimeZone("Asia/Dhaka") }.format(Date(ms))
}

@Composable
fun ProgressScreen(onBack: () -> Unit, viewModel: ProgressViewModel = hiltViewModel()) {
    val all by viewModel.activity.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    val now = System.currentTimeMillis()

    ScreenScaffold(title = stringResource(R.string.progress), onBack = onBack) { padding ->
        val activity = all.orEmpty()
        if (all != null && activity.isEmpty()) {
            MessageState(Icons.Outlined.Insights, stringResource(R.string.progress_empty), stringResource(R.string.profile_stats_empty), Modifier.padding(padding))
            return@ScreenScaffold
        }
        val filtered = ProgressStats.filter(activity, period, now).filter { subject == null || it.subjectId == subject }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Period.entries.forEach { p -> FilterChip(selected = period == p, onClick = { period = p }, label = { Text(stringResource(periodLabels.getValue(p))) }) }
                }
            }
            item { SummaryCard(ProgressStats.summarize(filtered), ProgressStats.streak(activity, now)) }
            item { WeekChart(ProgressStats.daily(activity, 7, now)) }
            val insights = ProgressStats.insights(activity, now)
            if (insights.isNotEmpty()) item {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.insights), style = MaterialTheme.typography.titleMedium)
                        insights.forEach { Text("• " + insightText(it, viewModel::subjectName), style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            }
            item { SubjectBars(ProgressStats.bySubject(ProgressStats.filter(activity, period, now)), viewModel::subjectName) }
            item {
                val ids = activity.map { it.subjectId }.distinct()
                Column {
                    Text(stringResource(R.string.history), style = MaterialTheme.typography.titleMedium)
                    if (ids.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = subject == null, onClick = { subject = null }, label = { Text(stringResource(R.string.filter_all)) })
                        ids.forEach { id -> FilterChip(selected = subject == id, onClick = { subject = id }, label = { Text(viewModel.subjectName(id)) }) }
                    }
                }
            }
            if (filtered.isEmpty()) item { Text(stringResource(R.string.nothing_in_period), style = MaterialTheme.typography.bodyMedium) }
            items(filtered.take(100)) { HistoryRow(it, viewModel.subjectName(it.subjectId)) }
        }
    }
}

@Composable
private fun insightText(i: Insight, name: (String) -> String): String = when (i) {
    is Insight.OverallChange -> stringResource(if (i.points > 0) R.string.insight_up else R.string.insight_down, localizedNumber(abs(i.points)))
    is Insight.SubjectChange -> stringResource(if (i.points > 0) R.string.insight_subject_up else R.string.insight_subject_down, name(i.subjectId), localizedNumber(abs(i.points)))
    is Insight.Strongest -> stringResource(R.string.insight_strongest, name(i.subjectId), localizedNumber(i.accuracy))
    is Insight.NeedsPractice -> stringResource(R.string.insight_practice, name(i.subjectId), localizedNumber(i.accuracy))
}

@Composable
private fun percent(v: Double?): String = v?.let { "${localizedNumber(it.roundToInt())}%" } ?: "—"

@Composable
private fun SummaryCard(s: Summary, streak: Int) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Tile(stringResource(R.string.stat_sessions), localizedNumber(s.sessions), Modifier.weight(1f))
                Tile(stringResource(R.string.stat_accuracy), percent(s.accuracy), Modifier.weight(1f))
                Tile(stringResource(R.string.stat_average), percent(s.averagePercent), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth()) {
                Tile(stringResource(R.string.stat_questions), localizedNumber(s.questions), Modifier.weight(1f))
                Tile(stringResource(R.string.stat_time), stringResource(R.string.minutes_short, localizedNumber((s.studySec + 59) / 60)), Modifier.weight(1f))
                Tile(stringResource(R.string.stat_streak), stringResource(R.string.days_short, localizedNumber(streak)), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Questions answered per day; the filled part of each bar is the share answered correctly. */
@Composable
private fun WeekChart(days: List<Pair<Long, Summary>>) {
    val max = days.maxOf { it.second.questions }.coerceAtLeast(1)
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.chart_week), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.chart_week_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                days.forEach { (day, s) ->
                    val label = formatTime(ExamCalendar.dayStart(day) + 1, "EEE")
                    val description = "$label: ${localizedNumber(s.correct)}/${localizedNumber(s.questions)}"
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = description }) {
                        Text(if (s.questions > 0) localizedNumber(s.questions) else "", style = MaterialTheme.typography.labelSmall)
                        val full = (96 * s.questions / max).coerceAtLeast(if (s.questions > 0) 4 else 2)
                        Box(
                            Modifier.width(22.dp).height(full.dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                            if (s.questions > 0) Box(
                                Modifier.width(22.dp).height((full * s.correct / s.questions).dp).background(MaterialTheme.colorScheme.primary),
                            )
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SubjectBars(list: List<Pair<String, Summary>>, name: (String) -> String) {
    if (list.isEmpty()) return
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.by_subject), style = MaterialTheme.typography.titleMedium)
            list.forEach { (id, s) ->
                Column {
                    Row {
                        Text(name(id), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(percent(s.accuracy), style = MaterialTheme.typography.bodyMedium)
                    }
                    LinearProgressIndicator(progress = { ((s.accuracy ?: 0.0) / 100).toFloat() }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun HistoryRow(a: Activity, subject: String) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(if (a.verified) "${a.title} · $subject" else subject, style = MaterialTheme.typography.titleSmall)
                Text(formatTime(a.at, "d MMM, h:mm a"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (a.verified) LabeledChip(stringResource(R.string.verified_exam), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                else LabeledChip(stringResource(R.string.practice_label), MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("${localizedMarks(a.obtained)}/${localizedMarks(a.totalMarks)}", style = MaterialTheme.typography.titleMedium)
        }
    }
}
