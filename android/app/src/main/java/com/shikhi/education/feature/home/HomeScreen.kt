package com.shikhi.education.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.InitialsAvatar
import com.shikhi.education.core.designsystem.classLabel
import com.shikhi.education.core.designsystem.groupLabel
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.exam.ExamCalendar
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.core.stats.Period
import com.shikhi.education.core.stats.ProgressStats
import com.shikhi.education.feature.progress.ProgressViewModel

@Composable
fun HomeScreen(
    profile: UserProfile,
    onOpenLearn: () -> Unit,
    onOpenExams: () -> Unit,
    onOpenTutor: () -> Unit,
    onOpenExam: (String) -> Unit,
    onOpenProgress: () -> Unit,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val activity by viewModel.activity.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val today = ProgressStats.summarize(ProgressStats.filter(activity.orEmpty(), Period.TODAY, now))
    val streak = ProgressStats.streak(activity.orEmpty(), now)
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Greeting
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.home_greeting, profile.displayName),
                    style = MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text(classLabel(profile.classLevel)) })
                    profile.group?.let { AssistChip(onClick = {}, label = { Text(groupLabel(it)) }) }
                }
            }
            InitialsAvatar(profile.displayName)
        }

        // Today's progress — shows only real data; nothing is fabricated.
        ElevatedCard(onClick = onOpenProgress, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Insights, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(stringResource(R.string.home_today_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (today.sessions == 0) stringResource(R.string.home_today_empty)
                        else stringResource(
                            R.string.home_today_summary, localizedNumber(today.sessions), localizedNumber(today.correct), localizedNumber(today.questions),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (streak > 0) Text(
                        stringResource(R.string.home_streak, localizedNumber(streak)),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }

        Card(
            onClick = { onOpenExam(ExamCalendar.dailyExamId(System.currentTimeMillis(), profile.classLevel)) },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text(stringResource(R.string.daily_challenge), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onPrimary)
                Text(stringResource(R.string.daily_challenge_desc), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary)
            }
        }

        Text(stringResource(R.string.home_quick_actions), style = MaterialTheme.typography.titleMedium)
        QuickAction(Icons.AutoMirrored.Outlined.MenuBook, R.string.home_action_learn, R.string.home_action_learn_desc, onOpenLearn)
        QuickAction(Icons.Outlined.Quiz, R.string.home_action_exam, R.string.home_action_exam_desc, onOpenExams)
        QuickAction(Icons.Outlined.AutoAwesome, R.string.home_action_tutor, R.string.home_action_tutor_desc, onOpenTutor)
    }
}

@Composable
private fun QuickAction(icon: ImageVector, title: Int, desc: Int, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}
