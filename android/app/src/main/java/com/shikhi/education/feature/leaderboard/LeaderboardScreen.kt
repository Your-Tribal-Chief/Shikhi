package com.shikhi.education.feature.leaderboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.shikhi.education.R
import com.shikhi.education.core.designsystem.ErrorState
import com.shikhi.education.core.designsystem.InitialsAvatar
import com.shikhi.education.core.designsystem.LoadingState
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.classLabel
import com.shikhi.education.core.designsystem.localizedMarks
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.exam.ExamCalendar
import com.shikhi.education.core.exam.ExamRepository
import com.shikhi.education.core.exam.LeaderboardView
import com.shikhi.education.core.model.UserProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LeaderboardUiState(
    val board: ExamCalendar.Board = ExamCalendar.Board.DAY,
    val view: LeaderboardView? = null,
    val failed: Boolean = false,
)

@HiltViewModel
class LeaderboardViewModel @Inject constructor(private val exams: ExamRepository) : ViewModel() {
    private val _state = MutableStateFlow(LeaderboardUiState())
    val state: StateFlow<LeaderboardUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun load(board: ExamCalendar.Board, classLevel: Int) {
        job?.cancel()
        _state.value = LeaderboardUiState(board)
        job = viewModelScope.launch {
            val result = exams.leaderboard(ExamCalendar.boardId(board, classLevel, System.currentTimeMillis()))
            _state.value = LeaderboardUiState(board, result.getOrNull(), result.isFailure)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaderboardScreen(profile: UserProfile, onBack: () -> Unit, viewModel: LeaderboardViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { viewModel.load(state.board, profile.classLevel) }
    val labels = listOf(R.string.board_today, R.string.board_week, R.string.board_month, R.string.board_all)

    ScreenScaffold(title = "${stringResource(R.string.leaderboard)} · ${classLabel(profile.classLevel)}", onBack = onBack) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            PrimaryTabRow(selectedTabIndex = state.board.ordinal) {
                ExamCalendar.Board.entries.forEach { b ->
                    Tab(selected = state.board == b, onClick = { viewModel.load(b, profile.classLevel) }, text = { Text(stringResource(labels[b.ordinal])) })
                }
            }
            val view = state.view
            when {
                state.failed -> ErrorState(stringResource(R.string.error_check_connection), onRetry = { viewModel.load(state.board, profile.classLevel) })
                view == null -> LoadingState()
                view.entries.isEmpty() -> MessageState(Icons.Outlined.EmojiEvents, stringResource(R.string.leaderboard_empty), stringResource(R.string.leaderboard_empty_message))
                else -> LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { MyStanding(view, profile.leaderboardOptIn) }
                    itemsIndexed(view.entries, key = { _, e -> e.uid }) { i, e ->
                        // Equal points share a rank.
                        val rank = view.entries.indexOfFirst { it.points == e.points } + 1
                        val me = e.uid == view.mine?.uid
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (me) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(localizedNumber(rank), style = MaterialTheme.typography.titleMedium, modifier = Modifier.width(36.dp))
                                InitialsAvatar(e.displayName, size = 36.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(e.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                    Text(
                                        stringResource(R.string.exams_count, localizedNumber(e.exams)),
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                                Text("${localizedMarks(e.points)}/${localizedMarks(e.possible)}", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyStanding(view: LeaderboardView, optedIn: Boolean) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val mine = view.mine
            if (mine == null) {
                Text(stringResource(if (optedIn) R.string.not_on_board else R.string.opted_out), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(
                    stringResource(R.string.my_rank, localizedNumber(view.myRank ?: 0), localizedNumber(view.participants)),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.my_points, localizedMarks(mine.points), localizedMarks(mine.possible)), style = MaterialTheme.typography.bodyMedium)
            }
            Text(stringResource(R.string.top_score, localizedMarks(view.entries.first().points)), style = MaterialTheme.typography.bodyMedium)
            // An average of one or two students would reveal individual scores.
            if (view.participants >= 3) view.average?.let {
                Text(stringResource(R.string.class_average, localizedMarks(Math.round(it * 10) / 10.0)), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
