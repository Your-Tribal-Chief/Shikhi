package com.shikhi.education.feature.written

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.shikhi.education.core.model.Text as LText
import com.shikhi.education.core.model.WrittenQuestion
import com.shikhi.education.feature.chapter.writtenTypeLabel
import com.shikhi.education.ui.navigation.WrittenDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

data class WrittenUiState(
    val loading: Boolean = true,
    val question: WrittenQuestion? = null,
    val language: AppLanguage = AppLanguage.BN,
)

@OptIn(FlowPreview::class)
@HiltViewModel
class WrittenDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: StudyRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val route: WrittenDetailRoute = savedStateHandle.toRoute()
    private val _state = MutableStateFlow(WrittenUiState())
    val state: StateFlow<WrittenUiState> = _state.asStateFlow()

    /** The student's own practice answer, stored only on this device. */
    val draft = MutableStateFlow("")
    private var draftLoaded = false

    init {
        viewModelScope.launch {
            val q = repository.bundle(route.chapterId)?.written?.firstOrNull { it.id == route.questionId }
            _state.value = WrittenUiState(loading = false, question = q, language = settings.currentLanguage())
            draft.value = repository.observeDraft(route.questionId).first()
            draftLoaded = true
        }
        viewModelScope.launch {
            draft.drop(1).debounce(600).collect { text ->
                if (draftLoaded) repository.saveDraft(route.questionId, text)
            }
        }
    }

    fun onDraft(text: String) { draft.value = text }
}

@Composable
fun WrittenDetailScreen(onBack: () -> Unit, viewModel: WrittenDetailViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    var showAnswer by rememberSaveable { mutableStateOf(false) }

    ScreenScaffold(title = stringResource(R.string.written_question), onBack = onBack) { padding ->
        val q = state.question
        when {
            state.loading -> LoadingState(Modifier.padding(padding))
            q == null -> MessageState(Icons.Outlined.Inventory2, stringResource(R.string.written_not_found), modifier = Modifier.padding(padding))
            else -> Column(
                Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val lang = state.language
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AssistChip(onClick = {}, label = { Text(stringResource(writtenTypeLabel(q.qType))) })
                    AssistChip(onClick = {}, label = { Text(stringResource(R.string.marks_label, localizedNumber(q.marks.toInt()))) })
                }
                q.stimulus?.let {
                    ElevatedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text(stringResource(R.string.stimulus), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            RichTextView(it.resolve(lang), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                RichTextView(q.question.resolve(lang), style = MaterialTheme.typography.titleMedium)
                q.parts?.forEach { part ->
                    RichTextView(
                        "${part.label}. ${part.text.resolve(lang)} (${localizedNumber(part.marks.toInt())})",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }

                Text(stringResource(R.string.practice_writing), style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = draft,
                    onValueChange = viewModel::onDraft,
                    placeholder = { Text(stringResource(R.string.practice_writing_hint)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
                )

                val hasAnswer = q.modelAnswer != null || q.parts?.any { it.answer != null } == true
                if (hasAnswer) {
                    TextButton(onClick = { showAnswer = !showAnswer }) {
                        Text(stringResource(if (showAnswer) R.string.hide_model_answer else R.string.show_model_answer))
                    }
                    if (showAnswer) ModelAnswer(q, lang)
                }
            }
        }
    }
}

@Composable
private fun ModelAnswer(q: WrittenQuestion, lang: AppLanguage) {
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Only human-verified answers are ever published, so this label is accurate.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    " " + stringResource(R.string.verified_model_answer),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            q.modelAnswer?.let { AnswerText(it, lang) }
            q.parts?.forEach { part ->
                part.answer?.let {
                    Text("${part.label}.", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    AnswerText(it, lang)
                }
            }
        }
    }
}

@Composable
private fun AnswerText(text: LText, lang: AppLanguage) {
    RichTextView(text.resolve(lang), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
}
