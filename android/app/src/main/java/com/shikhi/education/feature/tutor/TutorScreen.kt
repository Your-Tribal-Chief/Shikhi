package com.shikhi.education.feature.tutor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.shikhi.education.R
import com.shikhi.education.core.data.SettingsRepository
import com.shikhi.education.core.database.TutorMessageEntity
import com.shikhi.education.core.designsystem.MarkdownText
import com.shikhi.education.core.designsystem.MessageState
import com.shikhi.education.core.designsystem.ScreenScaffold
import com.shikhi.education.core.designsystem.localizedNumber
import com.shikhi.education.core.model.UserProfile
import com.shikhi.education.core.tutor.TutorError
import com.shikhi.education.core.tutor.TutorException
import com.shikhi.education.core.tutor.TutorInbox
import com.shikhi.education.core.tutor.TutorProtocol
import com.shikhi.education.core.tutor.TutorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TutorUiState(
    /** null while checking. */
    val ready: Boolean? = null,
    val sending: Boolean = false,
    val error: TutorError? = null,
    val remaining: Int? = null,
    val reported: Set<Long> = emptySet(),
)

@HiltViewModel
class TutorViewModel @Inject constructor(
    private val tutor: TutorRepository,
    private val settings: SettingsRepository,
    private val inbox: TutorInbox,
) : ViewModel() {
    private val _state = MutableStateFlow(TutorUiState())
    val state: StateFlow<TutorUiState> = _state.asStateFlow()
    val messages: StateFlow<List<TutorMessageEntity>> = tutor.messages.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun open(profile: UserProfile) {
        viewModelScope.launch {
            val ready = tutor.isReady()
            _state.update { it.copy(ready = ready, remaining = tutor.remainingToday()) }
            if (ready) inbox.pending.value?.let { inbox.pending.value = null; send(it, profile) }
        }
    }

    fun send(text: String, profile: UserProfile) {
        if (_state.value.sending || text.isBlank()) return
        _state.update { it.copy(sending = true, error = null) }
        viewModelScope.launch {
            val result = tutor.ask(text, profile, settings.currentLanguage())
            _state.update {
                it.copy(
                    sending = false, remaining = tutor.remainingToday(),
                    error = result.exceptionOrNull()?.let { e -> (e as? TutorException)?.error ?: TutorError.UNKNOWN },
                )
            }
        }
    }

    fun report(message: TutorMessageEntity) {
        viewModelScope.launch {
            if (tutor.report(message, "reported from the app").isSuccess) _state.update { it.copy(reported = it.reported + message.id) }
        }
    }

    fun clear() { viewModelScope.launch { tutor.clear() } }
}

@Composable
fun TutorScreen(profile: UserProfile, onOpenSettings: () -> Unit, viewModel: TutorViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    var input by rememberSaveable { mutableStateOf("") }
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    LaunchedEffect(Unit) { viewModel.open(profile) }
    LaunchedEffect(messages.size, state.sending) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.size) }

    ScreenScaffold(
        title = stringResource(R.string.nav_tutor),
        actions = {
            if (messages.isNotEmpty()) IconButton(onClick = { confirmClear = true }) {
                Icon(Icons.Outlined.DeleteSweep, contentDescription = stringResource(R.string.clear_chat))
            }
        },
    ) { padding ->
        if (state.ready == false) {
            MessageState(
                Icons.Outlined.AutoAwesome, stringResource(R.string.tutor_off_title), stringResource(R.string.tutor_off_message),
                Modifier.padding(padding), stringResource(R.string.settings_title), onOpenSettings,
            )
            return@ScreenScaffold
        }
        Column(Modifier.padding(padding).fillMaxSize().imePadding()) {
            LazyColumn(Modifier.weight(1f), state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Text(stringResource(R.string.tutor_notice), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(messages, key = { it.id }) { m -> Bubble(m, m.id in state.reported) { viewModel.report(m) } }
                item {
                    if (state.sending) CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp), strokeWidth = 2.dp)
                    state.error?.let { Text(errorText(it), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (messages.isEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.tutor_idea_1, R.string.tutor_idea_2, R.string.tutor_idea_3).forEach { id ->
                    val text = stringResource(id)
                    SuggestionChip(onClick = { viewModel.send(text, profile) }, label = { Text(text) })
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(TutorProtocol.MAX_INPUT) },
                    placeholder = { Text(stringResource(R.string.tutor_hint)) },
                    supportingText = state.remaining?.let { r -> { Text(stringResource(R.string.tutor_remaining, localizedNumber(r))) } },
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { viewModel.send(input, profile); input = "" }, enabled = input.isNotBlank() && !state.sending) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.action_send))
                }
            }
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        title = { Text(stringResource(R.string.clear_chat)) },
        text = { Text(stringResource(R.string.clear_chat_message)) },
        confirmButton = { TextButton(onClick = { confirmClear = false; viewModel.clear() }) { Text(stringResource(R.string.clear_chat)) } },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun Bubble(m: TutorMessageEntity, reported: Boolean, onReport: () -> Unit) {
    val mine = m.role == "user"
    Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
        Surface(
            color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.widthIn(max = 340.dp),
        ) {
            Column(Modifier.padding(12.dp)) {
                MarkdownText(m.text)
                if (!mine) TextButton(onClick = onReport, enabled = !reported) {
                    Text(stringResource(if (reported) R.string.reported else R.string.report_wrong), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun errorText(e: TutorError) = stringResource(
    when (e) {
        TutorError.NOT_CONFIGURED -> R.string.tutor_off_title
        TutorError.BAD_KEY -> R.string.tutor_error_key
        TutorError.RATE_LIMIT -> R.string.tutor_error_rate
        TutorError.DAILY_LIMIT -> R.string.tutor_error_daily
        TutorError.TOO_LONG -> R.string.tutor_error_long
        TutorError.NETWORK -> R.string.auth_error_network
        TutorError.UNKNOWN -> R.string.tutor_error_unknown
    },
)
